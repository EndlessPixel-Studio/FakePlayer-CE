package io.github.endlesspixel.fakeplayer.core.http;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerPingSetter;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
  private static final String R_CMD = "/cmd";
  private static final String R_KICKALL = "/kickall";
  private static final String R_KILLALL = "/killall";
  private static final String R_SAYALL = "/sayall";

  @FunctionalInterface
  private interface Endpoint {
    void handle(Exchange ex) throws IOException;
  }

  private final Map<String, Endpoint> routes = new LinkedHashMap<>();

  private final Map<String, ClientState> clients = new ConcurrentHashMap<>();

  private String token;

  private final HttpPlayerHandler playerHandlers;
  private final HttpActionHandler actionHandlers;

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
      AiChatConfig aiChatConfig) {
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
            aiChatConfig);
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
            aiChatConfig);
  }

  /** 监听所有地址且没有 Host/Origin 白名单时，HTTP 管理接口对任意来源可达。 */
  static boolean isExposedWithoutAllowlist(
      @Nullable String host, @Nullable List<String> allowedHosts) {
    var wildcardHost =
        host == null
            || host.isBlank()
            || host.equals("0.0.0.0")
            || host.equals("::")
            || host.equals("*");
    var noAllowlist = allowedHosts == null || allowedHosts.stream().allMatch(String::isBlank);
    return wildcardHost && noAllowlist;
  }

  public void start() {
    if (!config.isHttpAdminEnabled()) {
      return;
    }
    if (isExposedWithoutAllowlist(config.getHttpAdminHost(), config.getHttpAdminAllowedHosts())) {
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
    this.token = token;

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
          });
    } catch (Exception e) {
      log.log(Level.SEVERE, "Failed to start HTTP admin server", e);
      return;
    }
    log.info(
        "HTTP admin server started on "
            + config.getHttpAdminHost()
            + ":"
            + config.getHttpAdminPort());
  }

  private void registerRoutes() {
    routes.clear();
    routes.put(R_LIST, playerHandlers::handleList);
    routes.put(R_STATUS, playerHandlers::handleStatus);
    routes.put(R_INFO, playerHandlers::handleInfo);
    routes.put(R_SPAWN, playerHandlers::handleSpawn);
    routes.put(R_KICK, playerHandlers::handleKick);
    routes.put(R_KILL, playerHandlers::handleKill);
    routes.put(R_RESPAWN, playerHandlers::handleRespawn);
    routes.put(R_SAY, actionHandlers::handleSay);
    routes.put(R_AICHAT, actionHandlers::handleAiChat);
    routes.put(R_AICHAT_STOP, actionHandlers::handleAiChatStop);
    routes.put(R_ACTION, actionHandlers::handleAction);
    routes.put(R_STOP, actionHandlers::handleStop);
    routes.put(R_TELEPORT, actionHandlers::handleTeleport);
    routes.put(R_LOOK, actionHandlers::handleLook);
    routes.put(R_HOLD, actionHandlers::handleHold);
    routes.put(R_SWAP, actionHandlers::handleSwap);
    routes.put(R_GOTO, actionHandlers::handleGoto);
    routes.put(R_SETPING, actionHandlers::handleSetPing);
    routes.put(R_SNEAK, actionHandlers::handleSneak);
    routes.put(R_SPRINT, actionHandlers::handleSprint);
    routes.put(R_RELOAD, playerHandlers::handleReload);
    routes.put(R_CMD, actionHandlers::handleCmd);
    routes.put(R_KICKALL, playerHandlers::handleKickAll);
    routes.put(R_KILLALL, playerHandlers::handleKillAll);
    routes.put(R_SAYALL, playerHandlers::handleSayAll);
  }

  public void stop() {
    UndertowSupport.stop();
    clients.clear();
  }

  private void handleRequest(Exchange ex) throws IOException {
    var endpoint = routes.get(ex.getRequestURI().getPath());
    if (endpoint == null) {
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
    if (!authorize(ex)) {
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
    endpoint.handle(ex);
  }

  private ClientState client(String ip) {
    var state = clients.get(ip);
    if (state != null) {
      return state;
    }
    if (clients.size() >= MAX_TRACKED_CLIENTS) {
      var now = System.currentTimeMillis();
      clients.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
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

  private static final class ClientState {

    private final ArrayDeque<Long> requests = new ArrayDeque<>();

    private int failures;

    private long lastFailureAt;

    private long lockedUntil;

    synchronized boolean isLocked(long now) {
      return now < lockedUntil;
    }

    synchronized boolean isExpired(long now) {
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

  private boolean authorize(Exchange ex) {
    var auth = ex.getRequestHeader("Authorization");
    if (auth == null || !auth.regionMatches(true, 0, "Bearer ", 0, 7)) {
      return false;
    }
    var provided = auth.substring(7).trim();
    if (token == null || provided.isEmpty()) {
      return false;
    }
    return MessageDigest.isEqual(
        token.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8));
  }
}
