package io.github.endlesspixel.fakeplayer.core.http;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * HTTP {@code GET /events} 的 Server-Sent Events 事件中心。
 *
 * <p>事件在产生线程只做快照和入队，不直接写网络流；每个连接由独立的阻塞工作线程负责心跳与刷新，慢客户端队列满时丢弃低优先级事件并发送 {@code overflow} 事件。
 */
@Singleton
public class HttpEventManager {

  public static final String ENDPOINT = "events";

  public static final List<String> TYPES =
      List.of("spawn", "death", "remove", "chat", "action", "tps", "schedule");

  public static final Set<String> ALL_TYPES =
      Collections.unmodifiableSet(new LinkedHashSet<>(TYPES));

  private static final Logger log = Main.getInstance().getLogger();

  private static final int MIN_MAX_CONNECTIONS = 1;
  private static final int MAX_MAX_CONNECTIONS = 64;
  private static final int MAX_HEARTBEAT_SECONDS = 25;
  private static final long TPS_SAMPLE_PERIOD_SECONDS = 5L;

  private final FakeplayerConfig config;
  private final Set<Subscriber> subscribers = ConcurrentHashMap.newKeySet();
  private final Object registryLock = new Object();
  private final Object tpsLock = new Object();
  private final Object lifecycleLock = new Object();

  private final AtomicInteger peakSubscribers = new AtomicInteger();
  private final AtomicLong publishedTotal = new AtomicLong();
  private final AtomicLong droppedEventsTotal = new AtomicLong();
  private final AtomicLong spawnedTotal = new AtomicLong();

  private long lastTpsAlertAt;
  private boolean started;
  private boolean stopped;
  private @Nullable ScheduledExecutorService scheduler;
  private @Nullable ScheduledFuture<?> tpsTask;

  public enum Priority {
    LOW,
    NORMAL,
    HIGH
  }

  public record Event(
      @NotNull String type,
      long time,
      @NotNull Map<String, Object> data,
      @NotNull Priority priority) {

    public Event(@NotNull String type, long time, @NotNull Map<String, Object> data) {
      this(type, time, data, priorityFor(type));
    }

    public Event {
      data = Collections.unmodifiableMap(new LinkedHashMap<>(data));
    }
  }

  public record SubscriptionResult(
      @Nullable Subscriber subscriber, int status, @Nullable String message) {

    public boolean ok() {
      return subscriber != null;
    }
  }

  public final class Subscriber {

    private final @Nullable String keyIdentity;
    private final Set<String> types;
    private final int queueSize;
    private final Object lock = new Object();
    private final ArrayDeque<Event> queue;
    private boolean closed;
    private boolean overflowPending;
    private long pendingDropped;
    private long droppedTotal;

    private Subscriber(@Nullable HttpApiKey apiKey, @NotNull Set<String> types, int queueSize) {
      this.keyIdentity = apiKey == null ? null : apiKey.token();
      this.types = types;
      this.queueSize = Math.max(1, queueSize);
      this.queue = new ArrayDeque<>(Math.min(this.queueSize, 32));
    }

    public @NotNull Set<String> types() {
      return types;
    }

    public boolean accepts(@NotNull String type) {
      return types.contains("*") || types.contains(type);
    }

    public boolean isClosed() {
      synchronized (lock) {
        return closed;
      }
    }

    public int queuedSize() {
      synchronized (lock) {
        return queue.size();
      }
    }

    public long droppedCount() {
      synchronized (lock) {
        return droppedTotal;
      }
    }

    public void close() {
      synchronized (lock) {
        closed = true;
        queue.clear();
        lock.notifyAll();
      }
    }

    private boolean offer(@NotNull Event event) {
      synchronized (lock) {
        if (closed) {
          return false;
        }
        if (queue.size() >= queueSize) {
          droppedTotal++;
          HttpEventManager.this.droppedEventsTotal.incrementAndGet();
          pendingDropped++;
          overflowPending = true;
          // 队列满时优先丢弃队列里优先级更低的事件, 给高优先级事件腾位置; 否则丢弃新事件
          if (event.priority().ordinal() > Priority.LOW.ordinal()) {
            var iterator = queue.iterator();
            while (iterator.hasNext()) {
              var queued = iterator.next();
              if (queued.priority().ordinal() < event.priority().ordinal()) {
                iterator.remove();
                break;
              }
            }
          }
          if (queue.size() >= queueSize) {
            return false;
          }
        }
        queue.addLast(event);
        lock.notifyAll();
        return true;
      }
    }

    /**
     * 等待并取出下一个 SSE 帧；超时返回 {@code null}。
     *
     * @param timeoutMillis 最长等待毫秒数
     * @return 已格式化的 SSE 帧, 或超时/关闭时为 {@code null}
     */
    public @Nullable String pollFrame(long timeoutMillis) throws InterruptedException {
      synchronized (lock) {
        var deadline =
            System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(0L, timeoutMillis));
        while (true) {
          if (closed) {
            return null;
          }
          if (overflowPending) {
            overflowPending = false;
            var dropped = pendingDropped;
            pendingDropped = 0;
            return formatOverflow(dropped);
          }
          var event = queue.pollFirst();
          if (event != null) {
            return formatEvent(event);
          }
          var remaining = deadline - System.nanoTime();
          if (remaining <= 0L) {
            return null;
          }
          TimeUnit.NANOSECONDS.timedWait(lock, remaining);
        }
      }
    }
  }

  @Inject
  public HttpEventManager(FakeplayerConfig config) {
    this.config = config;
  }

  public static boolean isKnownType(@Nullable String type) {
    return type != null && ALL_TYPES.contains(type);
  }

  /**
   * 解析 {@code ?types=spawn,death}。
   *
   * @return 解析后的事件类型集合；省略、空白或 {@code all}/{@code *} 表示全部
   * @throws IllegalArgumentException 包含未知事件类型时抛出
   */
  public static @NotNull Set<String> parseTypes(@Nullable String raw) {
    if (raw == null || raw.isBlank()) {
      return ALL_TYPES;
    }
    var result = new LinkedHashSet<String>();
    for (var part : raw.split(",", -1)) {
      var type = part.trim().toLowerCase(Locale.ROOT);
      if (type.isEmpty()) {
        continue;
      }
      if ("*".equals(type) || "all".equals(type)) {
        return ALL_TYPES;
      }
      if (!ALL_TYPES.contains(type)) {
        throw new IllegalArgumentException(
            "Unknown event type: " + type + " (available: " + String.join(", ", TYPES) + ")");
      }
      result.add(type);
    }
    return result.isEmpty() ? ALL_TYPES : Collections.unmodifiableSet(result);
  }

  private static @NotNull Priority priorityFor(@NotNull String type) {
    return switch (type) {
      case "chat", "action" -> Priority.LOW;
      case "death", "tps" -> Priority.HIGH;
      default -> Priority.NORMAL;
    };
  }

  private static @NotNull String formatEvent(@NotNull Event event) {
    var payload = new LinkedHashMap<String, Object>();
    payload.put("time", event.time());
    payload.putAll(event.data());
    return "event: " + event.type() + "\ndata: " + HttpSupport.toJson(payload) + "\n\n";
  }

  private static @NotNull String formatOverflow(long dropped) {
    return "event: overflow\ndata: {\"time\":"
        + System.currentTimeMillis()
        + ",\"dropped\":"
        + dropped
        + "}\n\n";
  }

  public boolean isEnabled() {
    return config.isHttpAdminEventsEnabled();
  }

  public int subscriberCount() {
    return subscribers.size();
  }

  /**
   * 注册一个 SSE 连接。
   *
   * @param apiKey 鉴权命中的 API Key
   * @param types 订户关心的事件类型
   * @return 注册结果；失败时给出 HTTP 状态码和原因
   */
  public @NotNull SubscriptionResult subscribe(
      @Nullable HttpApiKey apiKey, @NotNull Set<String> types) {
    if (!isEnabled()) {
      return new SubscriptionResult(null, 403, "Event stream is disabled");
    }
    var normalizedTypes =
        types == null || types.isEmpty()
            ? ALL_TYPES
            : Collections.unmodifiableSet(new LinkedHashSet<>(types));
    var maxConnections = maxConnections();
    var maxPerKey = maxConnectionsPerKey();
    var queueSize = queueSize();
    synchronized (registryLock) {
      if (subscribers.size() >= maxConnections) {
        return new SubscriptionResult(
            null, 429, "Too many event stream connections (limit " + maxConnections + ")");
      }
      if (apiKey != null) {
        var keyIdentity = apiKey.token();
        var forKey =
            subscribers.stream()
                .filter(sub -> Objects.equals(sub.keyIdentity, keyIdentity))
                .count();
        if (forKey >= maxPerKey) {
          return new SubscriptionResult(
              null,
              429,
              "Too many event stream connections for this API key (limit " + maxPerKey + ")");
        }
      }
      var subscriber = new Subscriber(apiKey, normalizedTypes, queueSize);
      subscribers.add(subscriber);
      int count = subscribers.size();
      peakSubscribers.accumulateAndGet(count, Math::max);
      return new SubscriptionResult(subscriber, 200, null);
    }
  }

  public void unsubscribe(@Nullable Subscriber subscriber) {
    if (subscriber == null) {
      return;
    }
    subscribers.remove(subscriber);
    subscriber.close();
  }

  /** 关闭全部活动 SSE 连接, 触发对应 handler 退出并清理订阅表。 */
  public void closeAll() {
    List<Subscriber> copy;
    synchronized (registryLock) {
      copy = new ArrayList<>(subscribers);
      subscribers.clear();
    }
    for (var subscriber : copy) {
      subscriber.close();
    }
  }

  /**
   * 向所有订阅了对应类型且队列未满的连接入队一个事件。
   *
   * <p>本方法不写网络流，也不会阻塞在慢客户端上。
   */
  public void publish(@NotNull Event event) {
    if (!isEnabled() || subscribers.isEmpty()) {
      return;
    }
    publishedTotal.incrementAndGet();
    for (var subscriber : subscribers) {
      if (!subscriber.isClosed() && subscriber.accepts(event.type())) {
        subscriber.offer(event);
      }
    }
  }

  public int peakSubscribers() {
    return peakSubscribers.get();
  }

  public long publishedTotal() {
    return publishedTotal.get();
  }

  public long droppedEventsTotal() {
    return droppedEventsTotal.get();
  }

  public long spawnedTotal() {
    return spawnedTotal.get();
  }

  public int maxConnectionsPublic() {
    return maxConnections();
  }

  public boolean hasSubscribersFor(@NotNull String type) {
    if (!isEnabled() || subscribers.isEmpty()) {
      return false;
    }
    for (var subscriber : subscribers) {
      if (!subscriber.isClosed() && subscriber.accepts(type)) {
        return true;
      }
    }
    return false;
  }

  private int maxConnections() {
    return Math.max(
        MIN_MAX_CONNECTIONS,
        Math.min(MAX_MAX_CONNECTIONS, config.getHttpAdminEventsMaxConnections()));
  }

  private int maxConnectionsPerKey() {
    return Math.max(1, config.getHttpAdminEventsMaxConnectionsPerKey());
  }

  private int queueSize() {
    return Math.max(1, config.getHttpAdminEventsQueueSize());
  }

  private long heartbeatMillis() {
    var seconds =
        Math.max(1, Math.min(MAX_HEARTBEAT_SECONDS, config.getHttpAdminEventsHeartbeatSeconds()));
    return seconds * 1000L;
  }

  /**
   * 在 SSE 连接的阻塞工作线程里持续写帧、发送心跳并在关闭/断线时返回。
   *
   * <p>调用方负责在 finally 中 {@link #unsubscribe(Subscriber)} 并关闭 exchange。
   */
  void stream(@NotNull Subscriber subscriber, @NotNull Exchange exchange, @NotNull OutputStream out)
      throws IOException {
    var heartbeatMillis = heartbeatMillis();
    write(out, ": connected\n\n");
    var nextHeartbeatAt = System.currentTimeMillis() + heartbeatMillis;
    while (!subscriber.isClosed()
        && exchange.isConnectionOpen()
        && !Thread.currentThread().isInterrupted()) {
      var now = System.currentTimeMillis();
      var wait = Math.max(0L, Math.min(1000L, nextHeartbeatAt - now));
      String frame;
      try {
        frame = subscriber.pollFrame(wait);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      }
      if (frame != null) {
        write(out, frame);
        nextHeartbeatAt = System.currentTimeMillis() + heartbeatMillis;
        continue;
      }
      if (subscriber.isClosed() || !exchange.isConnectionOpen()) {
        break;
      }
      if (System.currentTimeMillis() >= nextHeartbeatAt) {
        write(out, ": heartbeat\n\n");
        nextHeartbeatAt = System.currentTimeMillis() + heartbeatMillis;
      }
    }
  }

  private static void write(@NotNull OutputStream out, @NotNull String frame) throws IOException {
    out.write(frame.getBytes(StandardCharsets.UTF_8));
    out.flush();
  }

  public void publishSpawn(@NotNull Player player, @Nullable String owner) {
    spawnedTotal.incrementAndGet();
    if (!hasSubscribersFor("spawn")) {
      return;
    }
    publish(
        new Event("spawn", System.currentTimeMillis(), playerData(player, owner), Priority.NORMAL));
  }

  public void publishDeath(
      @NotNull Player player, @Nullable String owner, @Nullable String message) {
    if (!hasSubscribersFor("death")) {
      return;
    }
    var data = playerData(player, owner);
    if (message != null && !message.isBlank()) {
      data.put("message", message);
    }
    publish(new Event("death", System.currentTimeMillis(), data, Priority.HIGH));
  }

  public void publishRemove(
      @NotNull Player player, @Nullable String owner, @Nullable String reason) {
    if (!hasSubscribersFor("remove")) {
      return;
    }
    var data = playerData(player, owner);
    if (reason != null && !reason.isBlank()) {
      data.put("reason", reason);
    }
    publish(new Event("remove", System.currentTimeMillis(), data, Priority.NORMAL));
  }

  public void publishChat(@NotNull Player player, @NotNull String message) {
    if (!hasSubscribersFor("chat")) {
      return;
    }
    var data = new LinkedHashMap<String, Object>();
    data.put("name", player.getName());
    var uuid = player.getUniqueId();
    if (uuid != null) {
      data.put("uuid", uuid.toString());
    }
    data.put("message", message);
    publish(new Event("chat", System.currentTimeMillis(), data, Priority.LOW));
  }

  public void publishAction(@NotNull Player player, @NotNull String action, @NotNull String state) {
    if (!hasSubscribersFor("action")) {
      return;
    }
    var data = new LinkedHashMap<String, Object>();
    data.put("name", player.getName());
    var uuid = player.getUniqueId();
    if (uuid != null) {
      data.put("uuid", uuid.toString());
    }
    data.put("action", action);
    data.put("state", state);
    publish(new Event("action", System.currentTimeMillis(), data, Priority.LOW));
  }

  public void publishTps(double tps, double threshold) {
    if (!hasSubscribersFor("tps")) {
      return;
    }
    var data = new LinkedHashMap<String, Object>();
    data.put("tps", tps);
    data.put("threshold", threshold);
    publish(new Event("tps", System.currentTimeMillis(), data, Priority.HIGH));
  }

  public void publishSchedule(
      @NotNull String setting,
      @NotNull String scene,
      @Nullable String profile,
      int players,
      double tps) {
    if (!hasSubscribersFor("schedule")) {
      return;
    }
    var data = new LinkedHashMap<String, Object>();
    data.put("setting", setting);
    data.put("scene", scene);
    if (profile != null) {
      data.put("profile", profile);
    }
    data.put("players", players);
    data.put("tps", tps);
    publish(new Event("schedule", System.currentTimeMillis(), data, Priority.NORMAL));
  }

  private static LinkedHashMap<String, Object> playerData(
      @NotNull Player player, @Nullable String owner) {
    var data = new LinkedHashMap<String, Object>();
    data.put("name", player.getName());
    var uuid = player.getUniqueId();
    if (uuid != null) {
      data.put("uuid", uuid.toString());
    }
    Location location = player.getLocation();
    if (location != null) {
      var world = location.getWorld();
      data.put("world", world == null ? null : world.getName());
      data.put("x", location.getX());
      data.put("y", location.getY());
      data.put("z", location.getZ());
    }
    if (owner != null && !owner.isBlank()) {
      data.put("owner", owner);
    }
    return data;
  }

  /** 启动 TPS 低阈值采样任务; HTTP 服务启动完成后调用。 */
  public void start() {
    synchronized (lifecycleLock) {
      if (stopped) {
        return;
      }
      started = true;
      scheduleTpsTaskLocked();
    }
  }

  /** 配置重载: 断开旧连接并按新配置重建 TPS 采样任务。 */
  public void reload() {
    closeAll();
    synchronized (lifecycleLock) {
      lastTpsAlertAt = 0L;
      if (started && !stopped) {
        scheduleTpsTaskLocked();
      }
    }
  }

  /** 插件关闭: 断开全部连接并释放采样线程。 */
  public void stop() {
    closeAll();
    synchronized (lifecycleLock) {
      stopped = true;
      started = false;
      if (tpsTask != null) {
        tpsTask.cancel(false);
        tpsTask = null;
      }
      if (scheduler != null) {
        scheduler.shutdownNow();
        scheduler = null;
      }
    }
  }

  private void scheduleTpsTaskLocked() {
    if (tpsTask != null) {
      tpsTask.cancel(false);
      tpsTask = null;
    }
    if (!isEnabled()) {
      return;
    }
    var threshold = config.getHttpAdminEventsTpsThreshold();
    if (!Double.isFinite(threshold) || threshold <= 0D) {
      return;
    }
    if (scheduler == null || scheduler.isShutdown()) {
      scheduler =
          Executors.newSingleThreadScheduledExecutor(
              runnable -> {
                var thread = new Thread(runnable, "FakePlayer-CE HTTP TPS monitor");
                thread.setDaemon(true);
                return thread;
              });
    }
    tpsTask =
        scheduler.scheduleWithFixedDelay(
            this::sampleTpsSafely, 1L, TPS_SAMPLE_PERIOD_SECONDS, TimeUnit.SECONDS);
  }

  private void sampleTpsSafely() {
    try {
      if (!hasSubscribersFor("tps")) {
        return;
      }
      var samples = Bukkit.getServer().getTPS();
      if (samples == null || samples.length == 0 || !Double.isFinite(samples[0])) {
        return;
      }
      checkTps(samples[0]);
    } catch (Throwable e) {
      log.log(Level.FINE, "Failed to sample TPS for HTTP events", e);
    }
  }

  /** 供采样任务与测试调用: 低于阈值且不在冷却期内时推送 tps 事件。 */
  void checkTps(double tps) {
    if (!Double.isFinite(tps) || !isEnabled()) {
      return;
    }
    var threshold = config.getHttpAdminEventsTpsThreshold();
    if (!Double.isFinite(threshold) || threshold <= 0D || tps >= threshold) {
      return;
    }
    var now = System.currentTimeMillis();
    var cooldownMillis = Math.max(0L, config.getHttpAdminEventsTpsCooldownSeconds()) * 1000L;
    synchronized (tpsLock) {
      if (lastTpsAlertAt != 0L && now - lastTpsAlertAt < cooldownMillis) {
        return;
      }
      lastTpsAlertAt = now;
    }
    publishTps(tps, threshold);
  }
}
