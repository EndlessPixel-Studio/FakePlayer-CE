package io.github.hello09x.fakeplayer.core.script;

import com.google.inject.Inject;
import com.google.inject.Provider;
import com.google.inject.Singleton;
import io.github.hello09x.devtools.core.utils.ComponentUtils;
import io.github.hello09x.fakeplayer.api.event.FakeplayerQuitEvent;
import io.github.hello09x.fakeplayer.api.event.FakeplayerSayEvent;
import io.github.hello09x.fakeplayer.api.event.FakeplayerSpawnedEvent;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 定时 / 事件触发脚本：按 {@code script.yml} 的 {@code triggers.entries} 自动运行 {@code .fpfunction}。
 *
 * <p>只负责触发时机与过滤，实际执行仍走 {@link ScriptManager}，因此命令白名单、文件大小与动作数上限、递归保护全部沿用。
 */
@Singleton
public class ScriptTriggerManager implements Listener {

  private static final long TPS_SAMPLE_PERIOD_TICKS = 100L;
  private static final long ERROR_LOG_INTERVAL_MILLIS = 60_000L;

  private final ScriptConfig scriptConfig;
  private final ScriptManager scriptManager;
  private final Provider<FakeplayerManager> managerProvider;
  private final Clock clock;
  private final Logger log;
  private final Object lifecycleLock = new Object();
  private final Map<String, Long> lastErrorLogAt = new ConcurrentHashMap<>();
  private final AtomicLong ticks = new AtomicLong();

  private volatile boolean started;
  private volatile boolean shutdown;
  private volatile List<TriggerState> states = List.of();
  private volatile List<TriggerState> tpsStates = List.of();
  private @Nullable TaskHandle tickerTask;

  @Inject
  public ScriptTriggerManager(
      ScriptConfig scriptConfig,
      ScriptManager scriptManager,
      Provider<FakeplayerManager> managerProvider) {
    this(scriptConfig, scriptManager, managerProvider, Clock.systemDefaultZone());
  }

  ScriptTriggerManager(
      ScriptConfig scriptConfig,
      ScriptManager scriptManager,
      Provider<FakeplayerManager> managerProvider,
      Clock clock) {
    this.scriptConfig = scriptConfig;
    this.scriptManager = scriptManager;
    this.managerProvider = managerProvider;
    this.clock = clock;
    this.log = Main.getInstance().getLogger();
  }

  /** 插件启用时调用：编译触发器并启动每秒检查一次的任务。 */
  public void start() {
    synchronized (lifecycleLock) {
      if (shutdown || started) {
        return;
      }
      started = true;
      rebuildLocked();
      scheduleTickerLocked();
    }
  }

  /** {@code /fp reload} 时重建触发器并取消旧的定时任务；未启动时只重建配置。 */
  public void reload() {
    synchronized (lifecycleLock) {
      if (shutdown) {
        return;
      }
      cancelTickerLocked();
      rebuildLocked();
      if (started) {
        scheduleTickerLocked();
      }
    }
  }

  /** 插件关闭时取消定时任务并停止触发。 */
  public void shutdown() {
    synchronized (lifecycleLock) {
      if (shutdown) {
        return;
      }
      shutdown = true;
      started = false;
      cancelTickerLocked();
      states = List.of();
      tpsStates = List.of();
    }
  }

  private void cancelTickerLocked() {
    if (tickerTask != null) {
      try {
        tickerTask.cancel();
      } catch (RuntimeException ignored) {
        // ignore cancellation failures during reload/shutdown
      }
      tickerTask = null;
    }
  }

  private void scheduleTickerLocked() {
    if (!started || shutdown) {
      return;
    }
    tickerTask = Schedulers.globalTimer(Main.getInstance(), 20L, 20L, this::tickSafely);
  }

  private void rebuildLocked() {
    var now = clock.millis();
    var built = new ArrayList<TriggerState>();
    var tps = new ArrayList<TriggerState>();
    for (var trigger : scriptConfig.getTriggers()) {
      CronExpression cron = null;
      if (trigger.cron() != null) {
        try {
          cron = CronExpression.parse(trigger.cron());
        } catch (IllegalArgumentException e) {
          log.warning(
              "Ignoring trigger '" + trigger.name() + "' with invalid cron: " + e.getMessage());
          continue;
        }
      }
      var state = new TriggerState(trigger, cron);
      if (cron != null) {
        state.nextRunAt = nextCronMillis(cron, trigger.timezone(), now);
      } else if (trigger.interval() != null) {
        state.nextRunAt = now + trigger.interval().toMillis();
      }
      if (trigger.isTpsEvent()) {
        tps.add(state);
      }
      built.add(state);
    }
    this.states = List.copyOf(built);
    this.tpsStates = List.copyOf(tps);
    this.ticks.set(0L);
  }

  private static long nextCronMillis(
      @NotNull CronExpression cron, @NotNull ZoneId zone, long afterEpochMillis) {
    var from = ZonedDateTime.ofInstant(Instant.ofEpochMilli(afterEpochMillis), zone);
    var next = cron.nextAfter(from);
    return next == null ? 0L : next.toInstant().toEpochMilli();
  }

  private void tickSafely() {
    try {
      this.tick();
    } catch (Throwable e) {
      logErrorThrottled("script-trigger-tick", "Script trigger ticker failed: " + e.getMessage());
    }
  }

  /** 每秒执行一次：处理到期的 cron / interval 触发器，并每 5 秒采样一次 TPS。 */
  void tick() {
    if (!started || shutdown) {
      return;
    }
    var now = clock.millis();
    for (var state : states) {
      if (!state.trigger.isScheduled()) {
        continue;
      }
      synchronized (state) {
        if (state.nextRunAt <= 0L || now < state.nextRunAt) {
          continue;
        }
        advanceSchedule(state, now);
      }
      fireState(state, Map.of());
    }
    if (ticks.incrementAndGet() % (TPS_SAMPLE_PERIOD_TICKS / 20L) == 0L && !tpsStates.isEmpty()) {
      sampleTps();
    }
  }

  private void advanceSchedule(@NotNull TriggerState state, long now) {
    var trigger = state.trigger;
    if (state.cron != null) {
      state.nextRunAt = nextCronMillis(state.cron, trigger.timezone(), now);
    } else if (trigger.interval() != null) {
      var interval = Math.max(1L, trigger.interval().toMillis());
      var next = state.nextRunAt + interval;
      if (next <= now) {
        // 服务器卡顿或 reload 后追赶时只安排下一次，避免集中补跑大量积压任务
        var missed = (now - next) / interval + 1L;
        next += missed * interval;
      }
      state.nextRunAt = next;
    } else {
      state.nextRunAt = 0L;
    }
  }

  private void sampleTps() {
    double[] samples;
    try {
      samples = Bukkit.getServer().getTPS();
    } catch (Throwable e) {
      return;
    }
    if (samples == null || samples.length == 0 || !Double.isFinite(samples[0])) {
      return;
    }
    var tps = samples[0];
    for (var state : tpsStates) {
      var threshold = state.trigger.tpsBelow();
      if (threshold == null || tps >= threshold) {
        continue;
      }
      var data = new LinkedHashMap<String, Object>();
      data.put("tps", tps);
      data.put("threshold", threshold);
      fireState(state, data);
    }
  }

  /** 处理一条事件（在触发线程上调用，调度到全局线程执行脚本）。 */
  public void handleEvent(@NotNull String type, @NotNull Map<String, Object> data) {
    if (!started || shutdown || states.isEmpty()) {
      return;
    }
    // 先在事件线程做一次轻量过滤与冷却预检，避免高频 chat/tps 事件堆积大量全局任务
    long now = clock.millis();
    boolean interested = false;
    for (var state : states) {
      if (state.trigger.event() != null
          && state.trigger.event().equals(type)
          && !isOnCooldown(state, now)
          && matchesFilters(state.trigger, data)) {
        interested = true;
        break;
      }
    }
    if (!interested) {
      return;
    }
    try {
      Schedulers.global(Main.getInstance(), () -> this.handleEventNow(type, data));
    } catch (RuntimeException e) {
      logErrorThrottled(
          "script-trigger-dispatch", "Failed to schedule script trigger: " + e.getMessage());
    }
  }

  void handleEventNow(@NotNull String type, @NotNull Map<String, Object> data) {
    if (shutdown) {
      return;
    }
    for (var state : states) {
      if (state.trigger.event() == null || !state.trigger.event().equals(type)) {
        continue;
      }
      if (!matchesFilters(state.trigger, data)) {
        continue;
      }
      fireState(state, data);
    }
  }

  private void fireState(@NotNull TriggerState state, @NotNull Map<String, Object> data) {
    var trigger = state.trigger;
    long now = clock.millis();
    synchronized (state) {
      if (isOnCooldownLocked(state, now)) {
        return;
      }
      state.lastFiredAt = now;
    }
    CommandSender sender;
    try {
      sender = Bukkit.getServer().getConsoleSender();
    } catch (RuntimeException e) {
      recordResult(state, now, "NO_SERVER");
      return;
    }
    var result =
        scriptManager.runAutomated(sender, trigger.script(), trigger.maxConcurrent(), false);
    recordResult(state, now, result.status().name());
    if (result.status() != ScriptManager.RunStatus.STARTED
        && result.status() != ScriptManager.RunStatus.BUSY) {
      logErrorThrottled(
          trigger.name(),
          "Script trigger '"
              + trigger.name()
              + "' failed to run '"
              + trigger.script()
              + "': "
              + result.status()
              + (result.message() == null ? "" : " (" + result.message() + ")"));
    }
  }

  private boolean isOnCooldown(@NotNull TriggerState state, long now) {
    synchronized (state) {
      return isOnCooldownLocked(state, now);
    }
  }

  private static boolean isOnCooldownLocked(@NotNull TriggerState state, long now) {
    var cooldown = state.trigger.cooldown().toMillis();
    return cooldown > 0 && state.lastFiredAt != 0L && now - state.lastFiredAt < cooldown;
  }

  private void recordResult(@NotNull TriggerState state, long now, @NotNull String status) {
    synchronized (state) {
      state.lastRunAt = now;
      state.lastStatus = status;
    }
  }

  private void logErrorThrottled(@NotNull String key, @NotNull String message) {
    long now = clock.millis();
    var previous = lastErrorLogAt.get(key);
    if (previous != null && now - previous < ERROR_LOG_INTERVAL_MILLIS) {
      return;
    }
    lastErrorLogAt.put(key, now);
    log.warning(message);
  }

  static boolean matchesFilters(@NotNull ScriptTrigger trigger, @NotNull Map<String, Object> data) {
    if (trigger.world() != null
        && !trigger.world().equalsIgnoreCase(stringValue(data.get("world")))) {
      return false;
    }
    if (trigger.fakeplayerPattern() != null
        && !globMatches(trigger.fakeplayerPattern(), stringValue(data.get("name")))) {
      return false;
    }
    if (trigger.creatorPattern() != null
        && !globMatches(trigger.creatorPattern(), stringValue(data.get("owner")))) {
      return false;
    }
    if (trigger.messageKeyword() != null
        && !stringValue(data.get("message"))
            .toLowerCase(Locale.ROOT)
            .contains(trigger.messageKeyword().toLowerCase(Locale.ROOT))) {
      return false;
    }
    if (trigger.scenePattern() != null
        && !globMatches(trigger.scenePattern(), stringValue(data.get("scene")))) {
      return false;
    }
    if (trigger.tpsBelow() != null) {
      var tps = doubleValue(data.get("tps"));
      if (tps == null || tps >= trigger.tpsBelow()) {
        return false;
      }
    }
    return true;
  }

  private static @NotNull String stringValue(@Nullable Object value) {
    return value == null ? "" : String.valueOf(value);
  }

  private static @Nullable Double doubleValue(@Nullable Object value) {
    if (value instanceof Number number) {
      var d = number.doubleValue();
      return Double.isFinite(d) ? d : null;
    }
    if (value instanceof String text) {
      try {
        var d = Double.parseDouble(text.trim());
        return Double.isFinite(d) ? d : null;
      } catch (NumberFormatException ignored) {
        return null;
      }
    }
    return null;
  }

  static boolean globMatches(@NotNull String pattern, @NotNull String value) {
    var regex = new StringBuilder("^");
    for (int i = 0; i < pattern.length(); i++) {
      char c = pattern.charAt(i);
      switch (c) {
        case '*' -> regex.append(".*");
        case '?' -> regex.append('.');
        default -> regex.append(Pattern.quote(String.valueOf(c)));
      }
    }
    regex.append('$');
    return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
        .matcher(value)
        .matches();
  }

  /** 供 {@code /fp script triggers} 展示的触发器摘要。 */
  public @NotNull List<String> describe() {
    var result = new ArrayList<String>();
    for (var state : states) {
      var trigger = state.trigger;
      var builder = new StringBuilder();
      builder.append(trigger.name()).append(" -> ").append(trigger.script()).append(" [");
      if (trigger.cron() != null) {
        builder.append("cron ").append(trigger.cron());
      } else if (trigger.interval() != null) {
        builder.append("interval ").append(formatDuration(trigger.interval()));
      } else {
        builder.append("event ").append(trigger.event());
      }
      builder.append("]");
      if (trigger.cooldown() != null && !trigger.cooldown().isZero()) {
        builder.append(" cooldown=").append(formatDuration(trigger.cooldown()));
      }
      long next;
      long last;
      String status;
      synchronized (state) {
        next = state.nextRunAt;
        last = state.lastRunAt;
        status = state.lastStatus;
      }
      if (trigger.isScheduled()) {
        builder.append(" next=").append(formatTime(next, trigger.timezone()));
      }
      builder
          .append(" last=")
          .append(formatTime(last, trigger.timezone()))
          .append(" status=")
          .append(status);
      result.add(builder.toString());
    }
    return result;
  }

  private static @NotNull String formatDuration(@NotNull java.time.Duration duration) {
    var millis = duration.toMillis();
    if (millis % 1000 == 0) {
      return (millis / 1000) + "s";
    }
    return millis + "ms";
  }

  private static @NotNull String formatTime(long epochMillis, @NotNull ZoneId zone) {
    if (epochMillis <= 0) {
      return "-";
    }
    return Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDateTime().toString();
  }

  /** 供调度器与内部调用的事件数据。 */
  public void onScheduleChange(
      @NotNull String setting,
      @NotNull String scene,
      @Nullable String profile,
      int players,
      double tps) {
    var data = new LinkedHashMap<String, Object>();
    data.put("setting", setting);
    data.put("scene", scene);
    if (profile != null) {
      data.put("profile", profile);
    }
    data.put("players", players);
    data.put("tps", tps);
    handleEvent("schedule", data);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onSpawned(@NotNull FakeplayerSpawnedEvent event) {
    dispatchPlayerEvent("spawn", event.getPlayer(), null);
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onSay(@NotNull FakeplayerSayEvent event) {
    dispatchPlayerEvent("chat", event.getPlayer(), event.getMessage());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(@NotNull FakeplayerQuitEvent event) {
    var reason = event.getReason() == null ? null : ComponentUtils.toString(event.getReason());
    dispatchPlayerEvent("remove", event.getPlayer(), reason);
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onDeath(@NotNull PlayerDeathEvent event) {
    var player = event.getPlayer();
    var manager = managerProvider.get();
    if (manager.isNotFake(player)) {
      return;
    }
    var message =
        event.deathMessage() == null ? null : ComponentUtils.toString(event.deathMessage());
    dispatchPlayerEvent("death", player, message);
  }

  private void dispatchPlayerEvent(
      @NotNull String type, @NotNull Player player, @Nullable String message) {
    if (!started || shutdown || states.isEmpty()) {
      return;
    }
    var data = new LinkedHashMap<String, Object>();
    data.put("name", player.getName());
    try {
      var uuid = player.getUniqueId();
      if (uuid != null) {
        data.put("uuid", uuid.toString());
      }
    } catch (RuntimeException ignored) {
      // ignore incomplete test/offline snapshots
    }
    try {
      var location = player.getLocation();
      if (location != null && location.getWorld() != null) {
        data.put("world", location.getWorld().getName());
      }
    } catch (RuntimeException ignored) {
      // ignore location failures on unloaded entities
    }
    try {
      var owner = managerProvider.get().getCreatorName(player);
      if (owner != null) {
        data.put("owner", owner);
      }
    } catch (RuntimeException ignored) {
      // ignore owner lookup failures
    }
    if (message != null) {
      data.put("message", message);
    }
    handleEvent(type, data);
  }

  private static final class TriggerState {
    private final ScriptTrigger trigger;
    private final @Nullable CronExpression cron;
    private volatile long nextRunAt;
    private long lastFiredAt;
    private volatile long lastRunAt;
    private volatile String lastStatus = "never";

    private TriggerState(ScriptTrigger trigger, @Nullable CronExpression cron) {
      this.trigger = trigger;
      this.cron = cron;
    }
  }
}
