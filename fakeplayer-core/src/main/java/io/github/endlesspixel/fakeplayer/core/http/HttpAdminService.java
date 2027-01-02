package io.github.endlesspixel.fakeplayer.core.http;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.endlesspixel.fakeplayer.core.manager.AutoScheduleManager;
import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.command.impl.SysInfoCommand;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerPingSetter;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.script.ScriptManager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Singleton
public class HttpAdminService extends HttpSupport {

  private static final int MAX_REQUEST_URI_LENGTH = 4096;

  private static final int MAX_TRACKED_CLIENTS = 1024;
  private static final String R_LIST = "/list";
  private static final String R_STATUS = "/status";
  private static final String R_INFO = "/info";
  private static final String R_SYSINFO = "/sysinfo";
  private static final String R_EVENTS = "/events";
  private static final String R_METRICS = "/metrics";
  private static final String R_SPAWN = "/spawn";
  private static final String R_KICK = "/kick";
  private static final String R_KILL = "/kill";
  private static final String R_RESPAWN = "/respawn";
  private static final String R_SAY = "/say";
  private static final String R_AICHAT = "/aichat";
  private static final String R_AICHAT_STOP = "/aichat/stop";
  private static final String R_ACTION = "/action";
  private static final String R_STOP = "/stop";
  private static final String R_TELEPORT = "/teleport";
  private static final String R_LOOK = "/look";
  private static final String R_HOLD = "/hold";
  private static final String R_SWAP = "/swap";
  private static final String R_GOTO = "/goto";
  private static final String R_SETPING = "/setping";
  private static final String R_SNEAK = "/sneak";
  private static final String R_SPRINT = "/sprint";
  private static final String R_RELOAD = "/reload";
  private static final String R_SCRIPT_LIST = "/script/list";
  private static final String R_SCRIPT_RUN = "/script/run";
  private static final String R_CMD = "/cmd";
  private static final String R_KICKALL = "/kickall";
  private static final String R_KILLALL = "/killall";
  private static final String R_SAYALL = "/sayall";

  @FunctionalInterface
  private interface Endpoint {
    void handle(Exchange ex) throws IOException;
  }

  /** 一个路由: 处理器 + 对应的接口名 (与 http-admin.interface.* 的键一致, 用于 API Key 白名单) */
  private record Route(@NotNull Endpoint handler, @NotNull String endpointKey) {}

  private final Map<String, Route> routes = new LinkedHashMap<>();

  private final Map<String, ClientState> clients = new ConcurrentHashMap<>();

  final ClientState overflowClient = new ClientState();

  private final AtomicLong lastClientCleanupAt = new AtomicLong();

  private HttpAdminAuth auth = new HttpAdminAuth(null, List.of());

  private final HttpPlayerHandler playerHandlers;
  private final HttpActionHandler actionHandlers;
  private final SysInfoCommand sysInfoCommand;
  private final HttpEventManager events;
  private final HttpMetrics metrics;
  private final HttpMetricsHandler metricsHandler;

  public HttpAdminService(
      FakeplayerManager manager,
      FakeplayerConfig config,
      ActionManager actionManager,
      NMSBridge bridge,
      FakeplayerList playerList,
      FakeplayerPingSetter pingSetter,
      PluginTranslator translator,
      AiChatManager aiChatManager,
      AiChatConfig aiChatConfig,
      ScriptManager scriptManager,
      SysInfoCommand sysInfoCommand) {
    this(
        manager,
        config,
        actionManager,
        bridge,
        playerList,
        pingSetter,
        translator,
        aiChatManager,
        aiChatConfig,
        scriptManager,
        sysInfoCommand,
        new HttpEventManager(config),
        new HttpMetrics(),
        null);
  }

  public HttpAdminService(
      FakeplayerManager manager,
      FakeplayerConfig config,
      ActionManager actionManager,
      NMSBridge bridge,
      FakeplayerList playerList,
      FakeplayerPingSetter pingSetter,
      PluginTranslator translator,
      AiChatManager aiChatManager,
      AiChatConfig aiChatConfig,
      ScriptManager scriptManager,
      SysInfoCommand sysInfoCommand,
      HttpEventManager events) {
    this(
        manager,
        config,
        actionManager,
        bridge,
        playerList,
        pingSetter,
        translator,
        aiChatManager,
        aiChatConfig,
        scriptManager,
        sysInfoCommand,
        events,
        new HttpMetrics(),
        null);
  }

  public HttpAdminService(
      FakeplayerManager manager,
      FakeplayerConfig config,
      ActionManager actionManager,
      NMSBridge bridge,
      FakeplayerList playerList,
      FakeplayerPingSetter pingSetter,
      PluginTranslator translator,
      AiChatManager aiChatManager,
      AiChatConfig aiChatConfig,
      ScriptManager scriptManager,
      SysInfoCommand sysInfoCommand,
      HttpEventManager events,
      HttpMetrics metrics) {
    this(
        manager,
        config,
        actionManager,
        bridge,
        playerList,
        pingSetter,
        translator,
        aiChatManager,
        aiChatConfig,
        scriptManager,
        sysInfoCommand,
        events,
        metrics,
        null);
  }

  @Inject
  public HttpAdminService(
      FakeplayerManager manager,
      FakeplayerConfig config,
      ActionManager actionManager,
      NMSBridge bridge,
      FakeplayerList playerList,
      FakeplayerPingSetter pingSetter,
      PluginTranslator translator,
      AiChatManager aiChatManager,
      AiChatConfig aiChatConfig,
      ScriptManager scriptManager,
      SysInfoCommand sysInfoCommand,
      HttpEventManager events,
      HttpMetrics metrics,
      @Nullable AutoScheduleManager autoScheduleManager) {
    super(
        manager,
        config,
        actionManager,
        bridge,
        playerList,
        pingSetter,
        translator,
        aiChatManager,
        aiChatConfig);
    this.events = events;
    this.metrics = metrics;
    this.metricsHandler =
        new HttpMetricsHandler(manager, actionManager, events, metrics, autoScheduleManager);
    this.playerHandlers =
        new HttpPlayerHandler(
            manager,
            config,
            actionManager,
            bridge,
            playerList,
            pingSetter,
            translator,
            aiChatManager,
            aiChatConfig,
            events);
    this.actionHandlers =
        new HttpActionHandler(
            manager,
            config,
            actionManager,
            bridge,
            playerList,
            pingSetter,
            translator,
            aiChatManager,
            aiChatConfig,
            scriptManager);
    this.sysInfoCommand = sysInfoCommand;
  }

  public void start() {
    if (!config.isHttpAdminEnabled()) {
      return;
    }
    if (HttpExposure.withoutAllowlist(
        config.getHttpAdminHost(), config.getHttpAdminAllowedHosts())) {
      log.warning(
          "http-admin.host is "
              + config.getHttpAdminHost()
              + " while http-admin.allowed-hosts is empty; the admin API is reachable from any"
              + " address. Bind to 127.0.0.1 or configure allowed-hosts.");
    }
    var token = config.getHttpAdminToken();
    if (token == null || token.isBlank()) {
      token = UUID.randomUUID().toString().replace("-", "");
      log.warning("http-admin.token is empty, an auto-generated token will be used: " + token);
    }
    var namedKeys = new ArrayList<HttpApiKey>();
    for (var key : config.getHttpAdminKeys()) {
      if (MessageDigest.isEqual(
          token.getBytes(StandardCharsets.UTF_8), key.token().getBytes(StandardCharsets.UTF_8))) {
        log.warning(
            "http-admin.keys: key '"
                + key.name()
                + "' uses the same token as http-admin.token and is ignored");
        continue;
      }
      namedKeys.add(key);
    }
    this.auth = new HttpAdminAuth(token, namedKeys);

    this.registerRoutes();

    try {
      UndertowSupport.start(
          config.getHttpAdminHost(),
          config.getHttpAdminPort(),
          exchange -> {
            try {
              this.handleRequest(exchange);
            } catch (IOException e) {
              throw new UncheckedIOException(e);
            }
          },
          Math.min(64, Math.max(1, config.getHttpAdminEventsMaxConnections())) + 4);
    } catch (Exception e) {
      log.log(Level.SEVERE, "Failed to start HTTP admin server", e);
      return;
    }
    events.start();
    log.info(
        "HTTP admin server started on "
            + config.getHttpAdminHost()
            + ":"
            + config.getHttpAdminPort());
  }

  private void registerRoutes() {
    routes.clear();
    routes.put(R_LIST, new Route(playerHandlers::handleList, "list"));
    routes.put(R_STATUS, new Route(playerHandlers::handleStatus, "status"));
    routes.put(R_INFO, new Route(playerHandlers::handleInfo, "info"));
    routes.put(R_SYSINFO, new Route(this::handleSysinfo, "sysinfo"));
    routes.put(R_EVENTS, new Route(this::handleEvents, "events"));
    routes.put(R_METRICS, new Route(this::handleMetrics, "metrics"));
    routes.put(R_SPAWN, new Route(playerHandlers::handleSpawn, "spawn"));
    routes.put(R_KICK, new Route(playerHandlers::handleKick, "kick"));
    routes.put(R_KILL, new Route(playerHandlers::handleKill, "kill"));
    routes.put(R_RESPAWN, new Route(playerHandlers::handleRespawn, "respawn"));
    routes.put(R_SAY, new Route(actionHandlers::handleSay, "say"));
    routes.put(R_AICHAT, new Route(actionHandlers::handleAiChat, "aichat"));
    routes.put(R_AICHAT_STOP, new Route(actionHandlers::handleAiChatStop, "aichat"));
    routes.put(R_ACTION, new Route(actionHandlers::handleAction, "action"));
    routes.put(R_STOP, new Route(actionHandlers::handleStop, "stop"));
    routes.put(R_TELEPORT, new Route(actionHandlers::handleTeleport, "teleport"));
    routes.put(R_LOOK, new Route(actionHandlers::handleLook, "look"));
    routes.put(R_HOLD, new Route(actionHandlers::handleHold, "hold"));
    routes.put(R_SWAP, new Route(actionHandlers::handleSwap, "swap"));
    routes.put(R_GOTO, new Route(actionHandlers::handleGoto, "goto"));
    routes.put(R_SETPING, new Route(actionHandlers::handleSetPing, "setping"));
    routes.put(R_SNEAK, new Route(actionHandlers::handleSneak, "sneak"));
    routes.put(R_SPRINT, new Route(actionHandlers::handleSprint, "sprint"));
    routes.put(R_RELOAD, new Route(playerHandlers::handleReload, "reload"));
    routes.put(R_SCRIPT_LIST, new Route(actionHandlers::handleScriptList, "script"));
    routes.put(R_SCRIPT_RUN, new Route(actionHandlers::handleScriptRun, "script"));
    routes.put(R_CMD, new Route(actionHandlers::handleCmd, "cmd"));
    routes.put(R_KICKALL, new Route(playerHandlers::handleKickAll, "batch"));
    routes.put(R_KILLALL, new Route(playerHandlers::handleKillAll, "batch"));
    routes.put(R_SAYALL, new Route(playerHandlers::handleSayAll, "batch"));
  }

  /** GET /sysinfo: 与 /fp sysinfo 同源数据, 直接返回 JSON, 不在磁盘生成诊断文件。 */
  private void handleSysinfo(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminSysinfo())) {
      return;
    }
    try {
      var data = callSync(sysInfoCommand::collect);
      logCall(ex, 200, "success", null);
      send(ex, 200, "application/json", toJson(data));
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  /** GET /metrics: Prometheus 文本格式运行指标，默认关闭，仅接受 Authorization 鉴权。 */
  private void handleMetrics(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminMetrics())) {
      return;
    }
    if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) {
      sendJson(ex, 405, "failure", "Method not allowed");
      return;
    }
    logCall(ex, 200, "success", null);
    var body = metricsHandler.render();
    send(ex, 200, "text/plain; version=0.0.4", body);
  }

  /** GET /events: Server-Sent Events 实时事件流。 */
  private void handleEvents(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminEventsEnabled())) {
      return;
    }
    if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) {
      sendJson(ex, 405, "failure", "Method not allowed");
      return;
    }
    Set<String> types;
    try {
      types = HttpEventManager.parseTypes(query(ex, "types"));
    } catch (IllegalArgumentException e) {
      sendJson(ex, 400, "failure", e.getMessage());
      return;
    }
    var result = events.subscribe(ex.getApiKey(), types);
    if (!result.ok()) {
      sendJson(ex, result.status(), "failure", result.message());
      return;
    }
    var subscriber = result.subscriber();
    ex.addResponseHeader("Content-Type", "text/event-stream; charset=utf-8");
    ex.addResponseHeader("Cache-Control", "no-cache");
    ex.addResponseHeader("Connection", "keep-alive");
    ex.addResponseHeader("X-Accel-Buffering", "no");
    ex.sendResponseHeaders(200, -1);
    logCall(ex, 200, "success", "SSE connected");
    try {
      events.stream(subscriber, ex, ex.getResponseBody());
    } catch (IOException e) {
      // 客户端断开是长连接的正常结束方式
    } finally {
      events.unsubscribe(subscriber);
      try {
        ex.close();
      } catch (RuntimeException ignored) {
      }
    }
  }

  /** 先关闭 SSE 长连接再停 Undertow, 避免阻塞工作线程拖慢服务器关闭。 */
  public void stop() {
    events.stop();
    UndertowSupport.stop();
    clients.clear();
  }

  HttpEventManager events() {
    return events;
  }

  private void handleRequest(Exchange ex) throws IOException {
    var path = ex.getRequestURI().getPath();
    var route = routes.get(path);
    if (route == null) {
      sendJsonNoQuery(ex, 404, "failure", "Not found");
      return;
    }
    if (ex.getRequestURI().toString().length() > MAX_REQUEST_URI_LENGTH) {
      sendJsonNoQuery(ex, 414, "failure", "Request URI too long");
      return;
    }

    var ip = remoteAddress(ex);
    var state = client(ip);
    var now = System.currentTimeMillis();
    if (state.isLocked(now)) {
      sendJsonNoQuery(ex, 429, "failure", "Too many failed attempts, try again later");
      return;
    }
    if (!state.allowRequest(now, config.getHttpAdminRequestsPerMinute())) {
      sendJsonNoQuery(ex, 429, "failure", "Too many requests");
      return;
    }
    if (!checkHost(ex) || !checkOrigin(ex)) {
      sendJsonNoQuery(ex, 403, "failure", "Host not allowed");
      return;
    }
    if (!applyCors(ex)) {
      sendJsonNoQuery(ex, 403, "failure", "Origin not allowed");
      return;
    }
    // 预检请求不带令牌, 必须在方法校验与鉴权之前处理
    if (handlePreflight(ex)) {
      return;
    }
    if (!isMethodAllowed(ex)) {
      sendJsonNoQuery(ex, 405, "failure", "Method not allowed");
      return;
    }
    var apiKey = this.auth.authenticate(ex.getRequestHeader("Authorization"));
    if (apiKey == null && R_EVENTS.equals(path) && "GET".equalsIgnoreCase(ex.getRequestMethod())) {
      // EventSource 无法设置 Authorization 请求头, 仅 /events 的 GET 允许用 ?token= 传递
      apiKey = this.auth.authenticateToken(query(ex, "token"));
    }
    if (apiKey == null) {
      if (state.recordFailure(
          now, config.getHttpAdminAuthFailures(), config.getHttpAdminLockoutSeconds() * 1000L)) {
        log.warning(
            "HTTP admin: too many failed attempts from "
                + ip
                + ", locked for "
                + config.getHttpAdminLockoutSeconds()
                + "s");
      }
      sendUnauthorized(ex);
      return;
    }
    state.recordSuccess();
    if (!apiKey.allows(route.endpointKey())) {
      sendJsonNoQuery(
          ex,
          403,
          "failure",
          "API key '"
              + apiKey.name()
              + "' is not allowed to access this interface ("
              + route.endpointKey()
              + ")");
      return;
    }
    ex.setApiKey(apiKey);
    route.handler().handle(ex);
  }

  ClientState client(String ip) {
    var state = clients.get(ip);
    if (state != null) {
      return state;
    }
    var now = System.currentTimeMillis();
    if (clients.size() >= MAX_TRACKED_CLIENTS) {
      var lastCleanup = lastClientCleanupAt.get();
      if (now - lastCleanup >= 30_000L && lastClientCleanupAt.compareAndSet(lastCleanup, now)) {
        clients.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
      }
      // 清理后仍满则走共享兜底状态, 既不突破上限也不因伪造源 IP 反复全表扫描
      if (clients.size() >= MAX_TRACKED_CLIENTS) {
        return this.overflowClient;
      }
    }
    return clients.computeIfAbsent(ip, key -> new ClientState());
  }

  private boolean checkHost(Exchange ex) {
    var allowed = config.getHttpAdminAllowedHosts();
    if (allowed == null || allowed.isEmpty()) {
      return true;
    }
    var host = ex.getRequestHeader("Host");
    return host != null && isAllowedHost(allowed, host);
  }

  private boolean checkOrigin(Exchange ex) {
    var origin = ex.getRequestHeader("Origin");
    if (origin == null || origin.isBlank()) {
      return true;
    }
    // 启用了 CORS 且来源在白名单里时, 允许它与 Host 不同源
    if (config.isHttpAdminCorsEnabled() && matchCorsOrigin(origin) != null) {
      return true;
    }
    var host = ex.getRequestHeader("Host");
    if (host == null) {
      return false;
    }
    var originHost = hostOf(origin);
    if (originHost == null) {
      return false;
    }
    if (originHost.equals(hostOf(host))) {
      return true;
    }
    var allowed = config.getHttpAdminAllowedHosts();
    return allowed != null && isAllowedHost(allowed, originHost);
  }

  /**
   * 匹配 CORS 来源。
   *
   * @param origin 浏览器发来的 Origin
   * @return 要回给浏览器的 Access-Control-Allow-Origin 值; {@code null} 表示不允许
   */
  private @Nullable String matchCorsOrigin(@NotNull String origin) {
    var allowed = config.getHttpAdminCorsOrigins();
    if (allowed == null || allowed.isEmpty()) {
      return null;
    }
    for (var rule : allowed) {
      if ("*".equals(rule)) {
        return "*";
      }
      if (rule.equalsIgnoreCase(origin)) {
        return origin;
      }
    }
    return null;
  }

  /**
   * 写入 CORS 响应头。
   *
   * <p>未启用 CORS 时什么都不做, 与旧行为一致 (浏览器会按同源策略拦掉跨域调用)。
   *
   * @param ex 请求
   * @return 来源是否被允许
   */
  private boolean applyCors(@NotNull Exchange ex) {
    if (!config.isHttpAdminCorsEnabled()) {
      return true;
    }
    var origin = ex.getRequestHeader("Origin");
    if (origin == null || origin.isBlank()) {
      // 同源请求或非浏览器客户端
      return true;
    }
    var allow = matchCorsOrigin(origin);
    if (allow == null) {
      return false;
    }
    ex.addResponseHeader("Access-Control-Allow-Origin", allow);
    // 回显来源时要声明 Vary, 避免缓存把某个来源的响应复用给另一个来源
    ex.addResponseHeader("Vary", "Origin");
    return true;
  }

  /**
   * 处理 CORS 预检请求。
   *
   * <p>预检不带 Authorization, 因此必须在鉴权之前应答, 否则浏览器拿到的 401 会让真正的请求发不出去。
   *
   * @param ex 请求
   * @return 已处理并写完响应时返回 {@code true}
   */
  private boolean handlePreflight(@NotNull Exchange ex) throws IOException {
    if (!config.isHttpAdminCorsEnabled()) {
      return false;
    }
    if (!"OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
      return false;
    }
    if (ex.getRequestHeader("Access-Control-Request-Method") == null) {
      return false;
    }
    ex.addResponseHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    ex.addResponseHeader("Access-Control-Allow-Headers", "Authorization, Content-Type");
    ex.addResponseHeader("Access-Control-Max-Age", String.valueOf(config.getHttpAdminCorsMaxAge()));
    // 204 不能带响应体, 也不该带 Content-Length, 交给服务器决定
    ex.sendResponseHeaders(204, -1);
    return true;
  }

  private static boolean isAllowedHost(List<String> allowed, String host) {
    var hostName = hostOf(host);
    if (hostName == null) {
      return false;
    }
    var rawHost = host.trim().toLowerCase(Locale.ROOT);
    for (var entry : allowed) {
      if (entry == null || entry.isBlank()) {
        continue;
      }
      var value = entry.trim().toLowerCase(Locale.ROOT);
      if (value.equals(rawHost) || value.equals(hostName)) {
        return true;
      }
    }
    return false;
  }

  private static @Nullable String hostOf(@Nullable String value) {
    if (value == null) {
      return null;
    }
    var host = value.trim();
    var schemeEnd = host.indexOf("://");
    if (schemeEnd >= 0) {
      host = host.substring(schemeEnd + 3);
    }
    var end = host.length();
    for (int i = 0; i < host.length(); i++) {
      var c = host.charAt(i);
      if (c == '/' || c == '?' || c == '#') {
        end = i;
        break;
      }
    }
    host = host.substring(0, end);
    if (host.isBlank()) {
      return null;
    }
    if (host.startsWith("[")) {
      var close = host.indexOf(']');
      return (close < 0 ? host : host.substring(0, close + 1)).toLowerCase(Locale.ROOT);
    }
    var colon = host.indexOf(':');
    return (colon < 0 ? host : host.substring(0, colon)).toLowerCase(Locale.ROOT);
  }

  static final class ClientState {

    private final ArrayDeque<Long> requests = new ArrayDeque<>();

    private int failures;

    private long lastFailureAt;

    private long lockedUntil;

    synchronized boolean isLocked(long now) {
      return now < lockedUntil;
    }

    synchronized boolean isExpired(long now) {
      // 只有 allowRequest 清理 requests 时, 发过请求的 IP 永远 requests 非空, 导致 clients 永不收缩
      var cutoff = now - 60_000L;
      while (!requests.isEmpty() && requests.peekFirst() < cutoff) {
        requests.pollFirst();
      }
      if (failures != 0 && now - lastFailureAt > 60_000L) {
        failures = 0;
      }
      return requests.isEmpty()
          && failures == 0
          && now - lastFailureAt > 300_000L
          && now >= lockedUntil;
    }

    synchronized boolean allowRequest(long now, int maxPerMinute) {
      var cutoff = now - 60_000L;
      while (!requests.isEmpty() && requests.peekFirst() < cutoff) {
        requests.pollFirst();
      }
      if (requests.size() >= maxPerMinute) {
        return false;
      }
      requests.addLast(now);
      return true;
    }

    synchronized boolean recordFailure(long now, int maxFailures, long lockMillis) {
      if (maxFailures <= 0) {
        return false;
      }
      if (now - lastFailureAt > 60_000L) {
        failures = 0;
      }
      lastFailureAt = now;
      if (++failures < maxFailures) {
        return false;
      }
      failures = 0;
      lockedUntil = now + lockMillis;
      return true;
    }

    synchronized void recordSuccess() {
      failures = 0;
    }
  }
}
