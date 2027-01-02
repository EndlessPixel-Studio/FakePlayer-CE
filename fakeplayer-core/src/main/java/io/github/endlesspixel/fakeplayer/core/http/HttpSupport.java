package io.github.endlesspixel.fakeplayer.core.http;

import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.endlesspixel.fakeplayer.core.audit.AuditLogService;
import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.constant.MetadataKeys;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerPingSetter;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** HTTP 管理接口共享基类: 持有依赖与所有 handler 共用的辅助方法。方法体从原 HttpAdminService 原样搬移。 */
abstract class HttpSupport {

  protected static final Logger log = Main.getInstance().getLogger();

  protected static final int MAX_LOG_LENGTH = 512;

  protected final FakeplayerManager manager;
  protected final FakeplayerConfig config;
  protected final ActionManager actionManager;
  protected final NMSBridge bridge;
  protected final FakeplayerList playerList;
  protected final FakeplayerPingSetter pingSetter;
  protected final PluginTranslator translator;
  protected final AiChatManager aiChatManager;
  protected final AiChatConfig aiChatConfig;

  protected HttpSupport(
      FakeplayerManager manager,
      FakeplayerConfig config,
      ActionManager actionManager,
      NMSBridge bridge,
      FakeplayerList playerList,
      FakeplayerPingSetter pingSetter,
      PluginTranslator translator,
      AiChatManager aiChatManager,
      AiChatConfig aiChatConfig) {
    this.manager = manager;
    this.config = config;
    this.actionManager = actionManager;
    this.bridge = bridge;
    this.playerList = playerList;
    this.pingSetter = pingSetter;
    this.translator = translator;
    this.aiChatManager = aiChatManager;
    this.aiChatConfig = aiChatConfig;
  }

  protected static String remoteAddress(Exchange ex) {
    var remote = ex.getRemoteAddress();
    return remote == null ? "unknown" : remote.getAddress().getHostAddress();
  }

  protected Map<String, Object> statusOf(Player fake) {
    var location = fake.getLocation();
    var inventory = fake.getInventory();
    var status = new LinkedHashMap<String, Object>();

    status.put("name", fake.getName());
    status.put("uuid", fake.getUniqueId().toString());
    status.put("world", location.getWorld() == null ? null : location.getWorld().getName());
    status.put("x", location.getX());
    status.put("y", location.getY());
    status.put("z", location.getZ());
    status.put("yaw", location.getYaw());
    status.put("pitch", location.getPitch());
    status.put("dead", fake.isDead());
    status.put("alive", !fake.isDead() && fake.isValid());
    status.put("health", fake.getHealth());
    status.put("max-health", fake.getMaxHealth());
    status.put("food-level", fake.getFoodLevel());
    status.put("saturation", fake.getSaturation());
    status.put("level", fake.getLevel());
    status.put("exp", fake.getExp());
    status.put("game-mode", fake.getGameMode().name());
    status.put("sneaking", fake.isSneaking());
    status.put("sprinting", fake.isSprinting());
    status.put("sleeping", fake.isSleeping());
    status.put("on-ground", fake.isOnGround());
    status.put("ping", fake.getPing());
    status.put("creator", manager.getCreatorName(fake));
    status.put("main-hand", inventory.getItemInMainHand().getType().name());
    status.put("off-hand", inventory.getItemInOffHand().getType().name());
    status.put("hotbar-slot", inventory.getHeldItemSlot() + 1);
    status.put("spawned-at", MetadataKeys.getSpawnedAt(fake));
    status.put(
        "actions",
        actionManager.getActiveActions(fake).stream().map(Enum::name).collect(Collectors.toList()));
    return status;
  }

  protected boolean preflight(Exchange ex, boolean enabled) throws IOException {
    if (!isMethodAllowed(ex)) {
      sendJson(ex, 405, "failure", "Method not allowed");
      return false;
    }
    if (!enabled) {
      sendJson(ex, 403, "failure", "Interface disabled");
      return false;
    }
    return true;
  }

  protected @NotNull Set<String> effectiveBlockedPlayers(@NotNull Exchange ex) {
    var global = config.getHttpAdminBlockedPlayers();
    if (global == null) {
      global = Set.of();
    }
    var apiKey = ex.getApiKey();
    if (apiKey == null || apiKey.blockedPlayers().isEmpty()) {
      return global;
    }
    if (global.isEmpty()) {
      return apiKey.blockedPlayers();
    }
    var merged = new HashSet<String>(global);
    merged.addAll(apiKey.blockedPlayers());
    return Set.copyOf(merged);
  }

  protected boolean isBlockedName(@NotNull Exchange ex, @Nullable String name) {
    if (name == null || name.isBlank()) {
      return false;
    }
    var normalized = name.trim().toLowerCase(Locale.ROOT);
    return this.effectiveBlockedPlayers(ex).contains(normalized);
  }

  /** 拒绝被全局或当前 API Key 黑名单封禁的假人; 返回 true 表示已写出 403 响应。 */
  protected boolean rejectBlocked(Exchange ex, @Nullable String... names) throws IOException {
    for (var name : names) {
      if (this.isBlockedName(ex, name)) {
        sendJson(ex, 403, "failure", "The fake player is blocked from HTTP API.");
        return true;
      }
    }
    return false;
  }

  /** 与 NameManager 创建假人时使用相同的前后缀规则, 用于在 spawn 前判断最终名称是否被封禁。 */
  protected @NotNull String decorateName(@NotNull String name) {
    if (StringUtils.isNotBlank(config.getNamePrefix())) {
      name = config.getNamePrefix().trim() + name;
    }
    if (StringUtils.isNotBlank(config.getNameSuffix())) {
      name = name + config.getNameSuffix().trim();
    }
    return name;
  }

  protected @Nullable Player requireFake(Exchange ex, @Nullable String name) throws IOException {
    if (name == null || name.isBlank()) {
      sendJson(ex, 400, "failure", "Name is required");
      return null;
    }
    if (this.rejectBlocked(ex, name)) {
      return null;
    }
    var fake = manager.get(name);
    if (fake == null) {
      sendJson(ex, 400, "failure", "The dummy does not exist.");
      return null;
    }
    if (this.rejectBlocked(ex, fake.getName())) {
      return null;
    }
    return fake;
  }

  /** 取 {@code name} 查询参数并定位假人; 失败时已写好错误响应。 */
  protected @Nullable Player requireFake(Exchange ex) throws IOException {
    return this.requireFake(ex, query(ex, "name"));
  }

  @FunctionalInterface
  protected interface EntityTask {
    void run(@NotNull Player fake) throws Exception;
  }

  /** 在假人实体线程执行任务, 并统一写出成功/失败响应。 */
  protected boolean withTarget(@NotNull Exchange ex, @NotNull EntityTask task) throws IOException {
    var fake = this.requireFake(ex);
    if (fake == null) {
      return false;
    }
    try {
      callOnEntity(
          fake,
          () -> {
            task.run(fake);
            return null;
          });
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
    return true;
  }

  protected static @Nullable Integer intQuery(Exchange ex, String key) {
    var raw = query(ex, key);
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return Integer.parseInt(raw.trim());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid number: " + key);
    }
  }

  protected static @Nullable Double doubleQuery(Exchange ex, String key) {
    var raw = query(ex, key);
    if (raw == null || raw.isBlank()) {
      return null;
    }
    final double value;
    try {
      value = Double.parseDouble(raw.trim());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid number: " + key);
    }
    // NaN / Infinity 能被 Double.parseDouble 接受, 但拿去传送会让假人落到非法坐标, 直接被客户端踢下线
    if (!Double.isFinite(value)) {
      throw new IllegalArgumentException("Invalid number: " + key);
    }
    return value;
  }

  protected static void setRotation(NMSServerPlayer handle, float yaw, float pitch) {
    handle.setYRot(yaw % 360);
    handle.setXRot(Math.max(-90F, Math.min(90F, pitch)));
  }

  protected static String actionNames() {
    return Arrays.stream(ActionType.values()).map(Enum::name).collect(Collectors.joining(", "));
  }

  protected static Map<String, Object> successWithCount(int count) {
    var payload = new LinkedHashMap<String, Object>();
    payload.put("status", "success");
    payload.put("count", count);
    return payload;
  }

  protected static <T> T callSync(Callable<T> callable) throws Exception {
    var future = Schedulers.callGlobal(Main.getInstance(), callable);
    try {
      return future.get(10, TimeUnit.SECONDS);
    } catch (TimeoutException e) {
      // Cancel queued work so a timed-out admin call cannot mutate the server later.
      future.cancel(true);
      throw new IllegalStateException("Timed out waiting for the main thread", e);
    }
  }

  /**
   * 在假人所属的实体线程执行并等待结果。
   *
   * <p>Folia 下实体只能在其所属区域线程操作, 全局线程也不行; Paper 下等价于主线程。
   */
  protected static <T> T callOnEntity(@NotNull Player player, @NotNull Callable<T> callable)
      throws Exception {
    var done = new CountDownLatch(1);
    var failure = new AtomicReference<Throwable>();
    var result = new AtomicReference<T>();
    var scheduled =
        Schedulers.entity(
            Main.getInstance(),
            player,
            () -> {
              try {
                result.set(callable.call());
              } catch (Throwable t) {
                failure.set(t);
              } finally {
                done.countDown();
              }
            });
    if (scheduled == null) {
      throw new IllegalStateException("Fake player is no longer available");
    }
    if (!done.await(5, TimeUnit.SECONDS)) {
      // 超时返回后响应已写出, 若任务还在队列里等待, 必须取消, 否则稍后仍会执行动作
      scheduled.cancel();
      throw new IllegalStateException("Timed out waiting for the fake player thread");
    }
    if (failure.get() != null) {
      throw new IllegalStateException(String.valueOf(failure.get().getMessage()));
    }
    return result.get();
  }

  protected void sendUnauthorized(Exchange ex) throws IOException {
    sendJsonNoQuery(
        ex, 401, "failure", "Unauthorized: pass the token via the Authorization: Bearer header");
  }

  protected static String query(Exchange ex, String key) {
    var params = queryParameters(ex);
    var values = params.get(key);
    return values == null || values.isEmpty() ? null : values.get(0);
  }

  private static @Nullable String rawQuery(Exchange ex) {
    var raw = ex.getRawQuery();
    if (raw != null) {
      return raw;
    }
    var uri = ex.getRequestURI();
    return uri != null ? uri.getRawQuery() : null;
  }

  private static Map<String, List<String>> queryParameters(Exchange ex) {
    var cached = ex.getQueryParameters();
    var raw = rawQuery(ex);
    // Mockito mock 未打桩 getQueryParameters() 时返回空 Map, 此时按原始串解析一次
    if (cached == null || (cached.isEmpty() && raw != null && !raw.isEmpty())) {
      return parseQuery(raw);
    }
    return cached;
  }

  static Map<String, List<String>> parseQuery(@Nullable String rawQuery) {
    if (rawQuery == null || rawQuery.isEmpty()) {
      return Map.of();
    }
    // 必须先按原始串切分再解码: 若先整体解码, %26/%3D 会把值切碎并伪造参数, 且二次解码会把 %2B 变成空格
    var result = new LinkedHashMap<String, List<String>>();
    for (var pair : rawQuery.split("&")) {
      if (pair.isEmpty()) {
        continue;
      }
      var eq = pair.indexOf('=');
      var rawKey = eq >= 0 ? pair.substring(0, eq) : pair;
      var rawValue = eq >= 0 ? pair.substring(eq + 1) : "";
      var key = decodeQueryPart(rawKey);
      if (key.isEmpty()) {
        continue;
      }
      result.computeIfAbsent(key, k -> new ArrayList<>()).add(decodeQueryPart(rawValue));
    }
    return Collections.unmodifiableMap(result);
  }

  private static String decodeQueryPart(String value) {
    try {
      return URLDecoder.decode(value, StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      return value;
    }
  }

  protected static String toJsonArray(List<String> items) {
    var sb = new StringBuilder("[");
    for (int i = 0; i < items.size(); i++) {
      if (i > 0) {
        sb.append(",");
      }
      sb.append("\"").append(escape(items.get(i))).append("\"");
    }
    return sb.append("]").toString();
  }

  protected static String toJson(@Nullable Object value) {
    if (value == null) {
      return "null";
    }
    if (value instanceof Map<?, ?> map) {
      var sb = new StringBuilder("{");
      var first = true;
      for (var entry : map.entrySet()) {
        if (!first) {
          sb.append(',');
        }
        first = false;
        sb.append('"')
            .append(escape(String.valueOf(entry.getKey())))
            .append("\":")
            .append(toJson(entry.getValue()));
      }
      return sb.append('}').toString();
    }
    if (value instanceof Iterable<?> iterable) {
      var sb = new StringBuilder("[");
      var first = true;
      for (var item : iterable) {
        if (!first) {
          sb.append(',');
        }
        first = false;
        sb.append(toJson(item));
      }
      return sb.append(']').toString();
    }
    if (value instanceof Double d) {
      return Double.isFinite(d) ? d.toString() : "null";
    }
    if (value instanceof Float f) {
      return Float.isFinite(f) ? f.toString() : "null";
    }
    if (value instanceof Number || value instanceof Boolean) {
      return value.toString();
    }
    return "\"" + escape(String.valueOf(value)) + "\"";
  }

  protected static String escape(String s) {
    var sb = new StringBuilder(s.length() + 16);
    for (var c : s.toCharArray()) {
      switch (c) {
        case '"' -> sb.append("\\\"");
        case '\\' -> sb.append("\\\\");
        case '\n' -> sb.append("\\n");
        case '\r' -> sb.append("\\r");
        case '\t' -> sb.append("\\t");
        case '\b' -> sb.append("\\b");
        case '\f' -> sb.append("\\f");
        default -> {
          if (c < 0x20 || c == 0x7f) {
            sb.append(String.format("\\u%04x", (int) c));
          } else {
            sb.append(c);
          }
        }
      }
    }
    return sb.toString();
  }

  protected static String rootMsg(Throwable e) {
    var t = e;
    while (t.getCause() != null) {
      t = t.getCause();
    }
    var m = t.getMessage();
    return m != null ? m : t.getClass().getSimpleName();
  }

  protected static String redactParam(String param) {
    var eq = param.indexOf('=');
    if (eq >= 0 && param.substring(0, eq).toLowerCase(Locale.ROOT).contains("token")) {
      return param.substring(0, eq) + "=***";
    }
    return param;
  }

  protected static String sanitize(String s) {
    var truncated = s.length() > MAX_LOG_LENGTH;
    var end = truncated ? MAX_LOG_LENGTH : s.length();
    var sb = new StringBuilder(end + 3);
    for (int i = 0; i < end; i++) {
      var c = s.charAt(i);
      sb.append(c < 0x20 || c == 0x7f ? '?' : c);
    }
    return truncated ? sb.append("...").toString() : sb.toString();
  }

  protected void sendJsonNoQuery(Exchange ex, int code, String status, String msg)
      throws IOException {
    logCall(ex, code, status, msg, false);
    writeJson(ex, code, status, msg);
  }

  protected void writeJson(Exchange ex, int code, String status, String msg) throws IOException {
    var body =
        msg == null
            ? "{\"status\":\"" + status + "\"}"
            : "{\"status\":\"" + status + "\",\"msg\":\"" + escape(msg) + "\"}";
    send(ex, code, "application/json", body);
  }

  protected void send(Exchange ex, int code, String contentType, String body) throws IOException {
    var bytes = body.getBytes(StandardCharsets.UTF_8);
    ex.addResponseHeader("Content-Type", contentType + "; charset=utf-8");
    ex.addResponseHeader("Cache-Control", "no-store");
    ex.addResponseHeader("X-Content-Type-Options", "nosniff");
    ex.sendResponseHeaders(code, bytes.length);
    try (OutputStream os = ex.getResponseBody()) {
      os.write(bytes);
    }
  }

  protected boolean isMethodAllowed(Exchange ex) {
    var method = ex.getRequestMethod();
    if ("POST".equalsIgnoreCase(method)) {
      return true;
    }
    return "GET".equalsIgnoreCase(method) && config.isHttpAdminAllowGet();
  }

  protected void sendJson(Exchange ex, int code, String status, String msg) throws IOException {
    logCall(ex, code, status, msg);
    writeJson(ex, code, status, msg);
  }

  protected void sendJson(Exchange ex, int code, Map<String, Object> payload) throws IOException {
    logCall(ex, code, String.valueOf(payload.getOrDefault("status", "success")), null);
    send(ex, code, "application/json", toJson(payload));
  }

  protected static void logCall(Exchange ex, int code, String status, String detail) {
    logCall(ex, code, status, detail, true);
  }

  protected static void logCall(
      Exchange ex, int code, String status, String detail, boolean withQuery) {
    var uri = ex.getRequestURI();
    var sb = new StringBuilder(uri.getPath());
    // 用未解码串切分再脱敏, 否则值里的 %26 会先变成 & 把后半段 token 暴露到日志
    var q = rawQuery(ex);
    if (withQuery && q != null && !q.isEmpty()) {
      sb.append('?')
          .append(
              Arrays.stream(q.split("&"))
                  .map(HttpAdminService::redactParam)
                  .collect(Collectors.joining("&")));
    }
    var metrics = HttpMetrics.current();
    if (metrics != null) {
      metrics.recordRequest(ex.getRequestMethod(), uri.getPath(), code);
    }
    var audit = AuditLogService.current();
    if (audit != null && audit.isEnabled()) {
      var target = query(ex, "name");
      if (target == null || target.isBlank()) {
        target = query(ex, "script");
      }
      audit.recordHttp(
          ex.getRequestMethod(),
          uri.getPath(),
          code,
          status == null ? "unknown" : status,
          detail,
          ex.getApiKey(),
          target);
    }
    log.info(
        "[HTTP] %s %s from %s -> %d %s%s"
            .formatted(
                ex.getRequestMethod(),
                sanitize(sb.toString()),
                remoteAddress(ex),
                code,
                status,
                detail == null ? "" : " (" + sanitize(detail) + ")"));
  }
}
