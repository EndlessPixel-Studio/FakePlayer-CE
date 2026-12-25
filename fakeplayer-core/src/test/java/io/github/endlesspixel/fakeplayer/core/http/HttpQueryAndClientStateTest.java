package io.github.endlesspixel.fakeplayer.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerPingSetter;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.script.ScriptManager;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpQueryAndClientStateTest {

  @BeforeEach
  void setupMain() throws Exception {
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("HttpQueryAndClientStateTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);
  }

  private static final class StubExchange implements Exchange {
    private final URI uri;
    private final String rawQuery;

    StubExchange(String uri) {
      this.uri = URI.create(uri);
      this.rawQuery = this.uri.getRawQuery();
    }

    StubExchange(URI uri, String rawQuery) {
      this.uri = uri;
      this.rawQuery = rawQuery;
    }

    @Override
    public String getRequestMethod() {
      return "GET";
    }

    @Override
    public URI getRequestURI() {
      return uri;
    }

    @Override
    public String getRawQuery() {
      return rawQuery;
    }

    @Override
    public String getRequestHeader(String name) {
      return null;
    }

    @Override
    public InetSocketAddress getRemoteAddress() {
      return new InetSocketAddress("127.0.0.1", 12345);
    }

    @Override
    public void addResponseHeader(String name, String value) {}

    @Override
    public void sendResponseHeaders(int status, long contentLength) {}

    @Override
    public OutputStream getResponseBody() {
      return new ByteArrayOutputStream();
    }

    @Override
    public void close() {}
  }

  @Test
  void queryDecodesOnceAfterSplittingRawPairs() {
    var ex =
        new StubExchange(
            "http://localhost/say?name=Bot_1&message=Tom%26Jerry%3Dhi&plus=C%2B%2B&space=a+b%20c");

    assertEquals("Bot_1", HttpSupport.query(ex, "name"));
    assertEquals("Tom&Jerry=hi", HttpSupport.query(ex, "message"));
    assertEquals("C++", HttpSupport.query(ex, "plus"));
    assertEquals("a b c", HttpSupport.query(ex, "space"));
    assertNull(HttpSupport.query(ex, "missing"));
    assertNull(HttpSupport.query(ex, "Jerry"));
  }

  @Test
  void malformedPercentEscapeFallsBackWithoutThrowing() {
    var ex = new StubExchange(URI.create("http://localhost/status"), "name=Bot&message=100%&x=%zz");
    assertEquals("Bot", HttpSupport.query(ex, "name"));
    assertEquals("100%", HttpSupport.query(ex, "message"));
    assertEquals("%zz", HttpSupport.query(ex, "x"));
  }

  @Test
  void mockExchangeWithOnlyRequestUriStubbedStillParsesQuery() {
    Exchange ex = mock(Exchange.class);
    when(ex.getRequestURI()).thenReturn(URI.create("http://localhost/kick?name=Bot%2B1"));
    when(ex.getRawQuery()).thenReturn(null);
    assertEquals("Bot+1", HttpSupport.query(ex, "name"));
  }

  @Test
  void defaultQueryParametersParsesRawValuesOncePerLookup() {
    var ex =
        new StubExchange(
            URI.create("http://localhost/say?name=Bot"), "name=Bot&message=Tom%26Jerry");
    assertEquals(
        Map.of("name", List.of("Bot"), "message", List.of("Tom&Jerry")), ex.getQueryParameters());
  }

  @Test
  void logRedactionDoesNotLeakEncodedAmpersandTokenParts() {
    Logger logger = Logger.getLogger("HttpQueryAndClientStateTest");
    var captured = new StringBuilder();
    Handler handler =
        new Handler() {
          @Override
          public void publish(LogRecord record) {
            captured.append(record.getMessage()).append('\n');
          }

          @Override
          public void flush() {}

          @Override
          public void close() {}
        };
    logger.addHandler(handler);
    try {
      var ex =
          new StubExchange(URI.create("http://localhost/status"), "token=super%26secret&name=Bot");
      HttpSupport.logCall(ex, 200, "success", null, true);
    } finally {
      logger.removeHandler(handler);
    }
    assertTrue(captured.toString().contains("token=***"), captured.toString());
    assertFalse(captured.toString().contains("super"), captured.toString());
    assertFalse(captured.toString().contains("secret"), captured.toString());
  }

  @Test
  void clientStateExpiresAfterOldRequestTimestampsArePruned() {
    long base = 10_000_000L;
    var state = new HttpAdminService.ClientState();
    assertTrue(state.allowRequest(base, 60));
    assertFalse(state.isExpired(base + 30_000L));
    assertTrue(state.isExpired(base + 400_000L));
  }

  @Test
  void clientStateExpiresDespiteStaleSingleFailure() {
    long base = 10_000_000L;
    var state = new HttpAdminService.ClientState();
    state.recordFailure(base, 5, 60_000L);
    assertFalse(state.isExpired(base + 120_000L));
    assertTrue(state.isExpired(base + 400_000L));
  }

  @Test
  void clientTrackingMapNeverGrowsPastConfiguredCap() throws Exception {
    var service =
        new HttpAdminService(
            mock(FakeplayerManager.class),
            mock(FakeplayerConfig.class),
            mock(ActionManager.class),
            mock(NMSBridge.class),
            mock(FakeplayerList.class),
            mock(FakeplayerPingSetter.class),
            mock(PluginTranslator.class),
            mock(AiChatManager.class),
            mock(AiChatConfig.class),
            mock(ScriptManager.class),
            mock(SysInfoCommand.class));

    HttpAdminService.ClientState first = null;
    long now = System.currentTimeMillis();
    for (int i = 0; i < 1500; i++) {
      var state = service.client("198.51.100." + i);
      if (i == 0) {
        first = state;
      }
      if (i < 1024) {
        assertNotNull(state);
        assertTrue(state.allowRequest(now, 60));
      } else {
        assertSame(service.overflowClient, state);
      }
    }
    assertSame(first, service.client("198.51.100.0"));

    Field field = HttpAdminService.class.getDeclaredField("clients");
    field.setAccessible(true);
    @SuppressWarnings("unchecked")
    Map<String, HttpAdminService.ClientState> clients =
        (Map<String, HttpAdminService.ClientState>) field.get(service);
    assertTrue(clients.size() <= 1024, "clients size=" + clients.size());
  }
}
