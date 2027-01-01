package io.github.endlesspixel.fakeplayer.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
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
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpEventsHttpTest {

  private FakeplayerConfig config;
  private HttpAdminService service;
  private Method handleRequest;
  private int remotePort = 12000;

  @BeforeEach
  void setup() throws Exception {
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("HttpEventsHttpTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);

    config = mock(FakeplayerConfig.class);
    when(config.isHttpAdminAllowGet()).thenReturn(true);
    when(config.getHttpAdminRequestsPerMinute()).thenReturn(120);
    when(config.getHttpAdminAuthFailures()).thenReturn(10);
    when(config.getHttpAdminLockoutSeconds()).thenReturn(60);
    when(config.getHttpAdminAllowedHosts()).thenReturn(List.of());
    when(config.isHttpAdminEventsEnabled()).thenReturn(false);

    var events = new HttpEventManager(config);
    service =
        new HttpAdminService(
            mock(FakeplayerManager.class),
            config,
            mock(ActionManager.class),
            mock(NMSBridge.class),
            mock(FakeplayerList.class),
            mock(FakeplayerPingSetter.class),
            mock(PluginTranslator.class),
            mock(AiChatManager.class),
            mock(AiChatConfig.class),
            mock(ScriptManager.class),
            mock(SysInfoCommand.class),
            events);

    var authField = HttpAdminService.class.getDeclaredField("auth");
    authField.setAccessible(true);
    authField.set(
        service,
        new HttpAdminAuth(
            "legacy-token",
            List.of(
                new HttpApiKey("events-only", "events-token", Set.of("events")),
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
  void eventsDisabledReturns403WithQueryToken() throws Exception {
    var ex = request("GET", "http://localhost/events?token=events-token", null);
    assertEquals(403, ex.status);
    assertTrue(ex.bodyText().contains("Interface disabled"), ex.bodyText());
  }

  @Test
  void queryTokenIsAcceptedOnlyForEventsGet() throws Exception {
    var list = request("GET", "http://localhost/list?token=legacy-token", null);
    assertEquals(401, list.status, list.bodyText());

    var postEvents = request("POST", "http://localhost/events?token=events-token", null);
    assertEquals(401, postEvents.status, postEvents.bodyText());

    var badEvents = request("GET", "http://localhost/events?token=wrong", null);
    assertEquals(401, badEvents.status, badEvents.bodyText());
  }

  @Test
  void eventsGetRequiresEventsScopeEvenWithValidToken() throws Exception {
    when(config.isHttpAdminEventsEnabled()).thenReturn(true);
    var ex = request("GET", "http://localhost/events?token=list-token", null);
    assertEquals(403, ex.status, ex.bodyText());
    assertTrue(ex.bodyText().contains("events"), ex.bodyText());
  }

  @Test
  void unknownTypesReturns400BeforeStartingStream() throws Exception {
    when(config.isHttpAdminEventsEnabled()).thenReturn(true);
    var ex = request("GET", "http://localhost/events?types=spawn,unknown&token=events-token", null);
    assertEquals(400, ex.status, ex.bodyText());
    assertTrue(ex.bodyText().contains("Unknown event type"), ex.bodyText());
  }

  @Test
  void bearerHeaderStillAuthenticatesEventsAndRejectsPost() throws Exception {
    when(config.isHttpAdminEventsEnabled()).thenReturn(true);
    var badTypes = request("GET", "http://localhost/events?types=nope", "Bearer legacy-token");
    assertEquals(400, badTypes.status, badTypes.bodyText());

    var post = request("POST", "http://localhost/events", "Bearer legacy-token");
    assertEquals(405, post.status, post.bodyText());
  }

  private static final class TestExchange implements Exchange {
    private final String method;
    private final URI uri;
    private final String authorization;
    private final InetSocketAddress remote;
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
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
    public void addResponseHeader(String name, String value) {}

    @Override
    public void sendResponseHeaders(int status, long contentLength) {
      this.status = status;
    }

    @Override
    public OutputStream getResponseBody() throws IOException {
      return body;
    }

    @Override
    public void close() {}
  }
}
