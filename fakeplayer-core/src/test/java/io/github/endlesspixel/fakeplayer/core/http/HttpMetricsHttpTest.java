package io.github.endlesspixel.fakeplayer.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.endlesspixel.fakeplayer.core.audit.AuditLogService;
import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.command.impl.SysInfoCommand;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerPingSetter;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.script.ScriptManager;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HttpMetricsHttpTest {

  @TempDir Path tempDir;

  private FakeplayerConfig config;
  private ActionManager actionManager;
  private HttpMetrics metrics;
  private HttpAdminService service;
  private Method handleRequest;
  private int remotePort = 15000;

  @BeforeEach
  void setup() throws Exception {
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("HttpMetricsHttpTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);

    config = mock(FakeplayerConfig.class);
    when(config.isHttpAdminAllowGet()).thenReturn(true);
    when(config.isHttpAdminMetrics()).thenReturn(true);
    when(config.getHttpAdminRequestsPerMinute()).thenReturn(120);
    when(config.getHttpAdminAuthFailures()).thenReturn(10);
    when(config.getHttpAdminLockoutSeconds()).thenReturn(60);
    when(config.getHttpAdminAllowedHosts()).thenReturn(List.of());
    when(config.isHttpAdminEventsEnabled()).thenReturn(true);
    when(config.getHttpAdminEventsMaxConnections()).thenReturn(16);
    when(config.getHttpAdminEventsMaxConnectionsPerKey()).thenReturn(4);
    when(config.getHttpAdminEventsQueueSize()).thenReturn(256);

    var manager = mock(FakeplayerManager.class);
    when(manager.getSize()).thenReturn(3);
    actionManager = mock(ActionManager.class);
    when(actionManager.activeActionCount()).thenReturn(5);
    when(actionManager.tickBudgetLimit()).thenReturn(200);
    when(actionManager.tickBudgetUsed()).thenReturn(7);
    when(actionManager.tickBudgetDeferredTotal()).thenReturn(9L);

    var events = new HttpEventManager(config);
    metrics = new HttpMetrics();
    service =
        new HttpAdminService(
            manager,
            config,
            actionManager,
            mock(NMSBridge.class),
            mock(FakeplayerList.class),
            mock(FakeplayerPingSetter.class),
            mock(PluginTranslator.class),
            mock(AiChatManager.class),
            mock(AiChatConfig.class),
            mock(ScriptManager.class),
            mock(SysInfoCommand.class),
            events,
            metrics);
    var authField = HttpAdminService.class.getDeclaredField("auth");
    authField.setAccessible(true);
    authField.set(
        service,
        new HttpAdminAuth(
            "legacy-token",
            List.of(
                new HttpApiKey("metrics-key", "metrics-token", Set.of("metrics")),
                new HttpApiKey("list-only", "list-token", Set.of("list")))));
    var register = HttpAdminService.class.getDeclaredMethod("registerRoutes");
    register.setAccessible(true);
    register.invoke(service);
    handleRequest = HttpAdminService.class.getDeclaredMethod("handleRequest", Exchange.class);
    handleRequest.setAccessible(true);
  }

  private TestExchange request(String method, String target, String authorization)
      throws Exception {
    var ex = new TestExchange(method, target, authorization, remotePort++);
    handleRequest.invoke(service, ex);
    return ex;
  }

  @Test
  void metricsReturnsPrometheusTextAndRecordsRequestCounts() throws Exception {
    var ex = request("GET", "http://localhost/metrics", "Bearer metrics-token");
    assertEquals(200, ex.status);
    assertTrue(
        ex.headers.get("Content-Type").startsWith("text/plain; version=0.0.4"),
        ex.headers.toString());
    var body = ex.bodyText();
    assertTrue(body.contains("fakeplayer_fakeplayers_online 3"), body);
    assertTrue(body.contains("fakeplayer_actions_active 5"), body);
    assertTrue(body.contains("fakeplayer_action_tick_budget_limit 200"), body);
    assertTrue(body.contains("fakeplayer_action_tick_budget_deferred_total 9"), body);
    assertTrue(body.contains("fakeplayer_sse_connections_max 16"), body);
    assertTrue(body.contains("# TYPE fakeplayer_http_requests_total counter"), body);
    assertTrue(
        body.contains(
            "fakeplayer_http_requests_total{method=\"GET\",path=\"/metrics\",status=\"200\"} 1"),
        body);
  }

  @Test
  void enabledAuditRecordsHttpCallsWithApiKeyName() throws Exception {
    when(config.isAuditEnabled()).thenReturn(true);
    when(config.getAuditRetentionDays()).thenReturn(30);
    when(config.getAuditMaxFileSizeMb()).thenReturn(1);
    var audit =
        new AuditLogService(
            config,
            tempDir.resolve("audit"),
            Clock.fixed(Instant.parse("2027-01-02T10:20:30Z"), ZoneOffset.UTC));
    try {
      var ex = request("GET", "http://localhost/metrics", "Bearer metrics-token");
      assertEquals(200, ex.status);
    } finally {
      audit.shutdown();
      when(config.isAuditEnabled()).thenReturn(false);
    }
    var lines = audit.recent(10);
    assertTrue(
        lines.stream()
            .anyMatch(
                line ->
                    line.contains("\"source_type\":\"http\"")
                        && line.contains("\"source\":\"metrics-key\"")
                        && line.contains("\"path\":\"/metrics\"")
                        && line.contains("\"status\":200")),
        lines.toString());
  }

  @Test
  void metricsRejectsQueryTokenAndWrongScope() throws Exception {
    var queryToken = request("GET", "http://localhost/metrics?token=metrics-token", null);
    assertEquals(401, queryToken.status, queryToken.bodyText());

    var wrongScope = request("GET", "http://localhost/metrics", "Bearer list-token");
    assertEquals(403, wrongScope.status, wrongScope.bodyText());
    assertTrue(wrongScope.bodyText().contains("metrics"), wrongScope.bodyText());
  }

  @Test
  void metricsDisabledByDefaultSwitchReturns403() throws Exception {
    when(config.isHttpAdminMetrics()).thenReturn(false);
    var ex = request("GET", "http://localhost/metrics", "Bearer metrics-token");
    assertEquals(403, ex.status, ex.bodyText());
    assertTrue(ex.bodyText().contains("Interface disabled"), ex.bodyText());
    assertFalse(ex.bodyText().contains("fakeplayer_fakeplayers_online"));
  }

  @Test
  void metricsOnlyAllowsGet() throws Exception {
    var post = request("POST", "http://localhost/metrics", "Bearer metrics-token");
    assertEquals(405, post.status, post.bodyText());
  }

  private static final class TestExchange implements Exchange {
    private final String method;
    private final URI uri;
    private final String authorization;
    private final InetSocketAddress remote;
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
    private final Map<String, String> headers = new HashMap<>();
    private HttpApiKey apiKey;
    private int status = -1;

    TestExchange(String method, String target, String authorization, int port) {
      this.method = method;
      this.uri = URI.create(target);
      this.authorization = authorization;
      this.remote = new InetSocketAddress("127.0.0.1", port);
    }

    String bodyText() {
      return body.toString(StandardCharsets.UTF_8);
    }

    @Override
    public String getRequestMethod() {
      return method;
    }

    @Override
    public URI getRequestURI() {
      return uri;
    }

    @Override
    public String getRequestHeader(String name) {
      return "Authorization".equalsIgnoreCase(name) ? authorization : null;
    }

    @Override
    public InetSocketAddress getRemoteAddress() {
      return remote;
    }

    @Override
    public void setApiKey(HttpApiKey apiKey) {
      this.apiKey = apiKey;
    }

    @Override
    public HttpApiKey getApiKey() {
      return apiKey;
    }

    @Override
    public void addResponseHeader(String name, String value) {
      headers.put(name, value);
    }

    @Override
    public void sendResponseHeaders(int status, long contentLength) {
      this.status = status;
    }

    @Override
    public OutputStream getResponseBody() {
      return body;
    }

    @Override
    public void close() {}
  }
}
