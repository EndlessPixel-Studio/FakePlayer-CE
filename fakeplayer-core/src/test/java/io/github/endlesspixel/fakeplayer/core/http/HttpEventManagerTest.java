package io.github.endlesspixel.fakeplayer.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HttpEventManagerTest {

  private FakeplayerConfig config;

  @BeforeEach
  void setup() throws Exception {
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("HttpEventManagerTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);

    config = mock(FakeplayerConfig.class);
    when(config.isHttpAdminEventsEnabled()).thenReturn(true);
    when(config.getHttpAdminEventsHeartbeatSeconds()).thenReturn(15);
    when(config.getHttpAdminEventsMaxConnections()).thenReturn(4);
    when(config.getHttpAdminEventsMaxConnectionsPerKey()).thenReturn(2);
    when(config.getHttpAdminEventsQueueSize()).thenReturn(16);
    when(config.getHttpAdminEventsTpsThreshold()).thenReturn(16.0);
    when(config.getHttpAdminEventsTpsCooldownSeconds()).thenReturn(30);
  }

  @Test
  void parseTypesAcceptsAllAliasesAndRejectsUnknownTypes() {
    assertEquals(HttpEventManager.ALL_TYPES, HttpEventManager.parseTypes(null));
    assertEquals(HttpEventManager.ALL_TYPES, HttpEventManager.parseTypes("  "));
    assertEquals(HttpEventManager.ALL_TYPES, HttpEventManager.parseTypes("*"));
    assertEquals(HttpEventManager.ALL_TYPES, HttpEventManager.parseTypes("all"));
    assertEquals(
        Set.of("spawn", "death"),
        HttpEventManager.parseTypes(" Spawn,D E A T H ".replace(" ", "")));
    var ex =
        assertThrows(
            IllegalArgumentException.class, () -> HttpEventManager.parseTypes("spawn,unknown"));
    assertTrue(ex.getMessage().contains("unknown"), ex.getMessage());
    assertTrue(ex.getMessage().contains("spawn"), ex.getMessage());
  }

  @Test
  void disabledManagerRejectsSubscriptions() {
    when(config.isHttpAdminEventsEnabled()).thenReturn(false);
    var manager = new HttpEventManager(config);
    var result = manager.subscribe(key("a", "token-a"), HttpEventManager.ALL_TYPES);
    assertFalse(result.ok());
    assertEquals(403, result.status());
    assertEquals("Event stream is disabled", result.message());
    assertEquals(0, manager.subscriberCount());
  }

  @Test
  void enforcesGlobalAndPerKeyConnectionLimits() {
    when(config.getHttpAdminEventsMaxConnections()).thenReturn(2);
    when(config.getHttpAdminEventsMaxConnectionsPerKey()).thenReturn(1);
    var manager = new HttpEventManager(config);
    var keyA = key("a", "token-a");
    var keyB = key("b", "token-b");
    var keyC = key("c", "token-c");

    var first = manager.subscribe(keyA, HttpEventManager.ALL_TYPES);
    assertTrue(first.ok());
    var secondSameKey = manager.subscribe(keyA, HttpEventManager.ALL_TYPES);
    assertEquals(429, secondSameKey.status());
    assertTrue(secondSameKey.message().contains("API key"), secondSameKey.message());

    var secondKey = manager.subscribe(keyB, HttpEventManager.ALL_TYPES);
    assertTrue(secondKey.ok());
    var thirdKey = manager.subscribe(keyC, HttpEventManager.ALL_TYPES);
    assertEquals(429, thirdKey.status());
    assertTrue(thirdKey.message().contains("limit 2"), thirdKey.message());

    manager.unsubscribe(first.subscriber());
    assertTrue(manager.subscribe(keyC, HttpEventManager.ALL_TYPES).ok());
    manager.closeAll();
    assertEquals(0, manager.subscriberCount());
    assertTrue(first.subscriber().isClosed());
  }

  @Test
  void filtersEventsAndFormatsSseFrame() throws Exception {
    var manager = new HttpEventManager(config);
    var result = manager.subscribe(key("a", "token-a"), Set.of("chat"));
    assertTrue(result.ok());
    var sub = result.subscriber();

    manager.publish(new HttpEventManager.Event("spawn", 123L, Map.of("name", "Bot")));
    assertNull(sub.pollFrame(10));

    manager.publish(
        new HttpEventManager.Event("chat", 456L, Map.of("name", "Bot", "message", "hi")));
    var frame = sub.pollFrame(100);
    assertNotNull(frame);
    assertTrue(frame.startsWith("event: chat\ndata: "), frame);
    assertTrue(frame.contains("\"time\":456"), frame);
    assertTrue(frame.contains("\"message\":\"hi\""), frame);
    assertTrue(frame.endsWith("\n\n"), frame);
  }

  @Test
  void slowClientOverflowDropsLowPriorityEventsAndKeepsHighPriority() throws Exception {
    when(config.getHttpAdminEventsQueueSize()).thenReturn(2);
    var manager = new HttpEventManager(config);
    var result = manager.subscribe(key("a", "token-a"), HttpEventManager.ALL_TYPES);
    assertTrue(result.ok());
    var sub = result.subscriber();

    manager.publish(new HttpEventManager.Event("chat", 1L, Map.of("message", "first")));
    manager.publish(new HttpEventManager.Event("chat", 2L, Map.of("message", "second")));
    assertEquals(2, sub.queuedSize());
    manager.publish(new HttpEventManager.Event("death", 3L, Map.of("name", "Bot")));
    assertEquals(2, sub.queuedSize());
    assertEquals(1L, sub.droppedCount());

    var overflow = sub.pollFrame(100);
    assertNotNull(overflow);
    assertTrue(overflow.startsWith("event: overflow\n"), overflow);
    assertTrue(overflow.contains("\"dropped\":1"), overflow);
    var remainingChat = sub.pollFrame(100);
    assertNotNull(remainingChat);
    assertTrue(remainingChat.contains("second"), remainingChat);
    var death = sub.pollFrame(100);
    assertNotNull(death);
    assertTrue(death.startsWith("event: death\n"), death);
  }

  @Test
  void fullQueueDropsLowPriorityNewEventAndMarksOverflow() throws Exception {
    when(config.getHttpAdminEventsQueueSize()).thenReturn(1);
    var manager = new HttpEventManager(config);
    var result = manager.subscribe(key("a", "token-a"), HttpEventManager.ALL_TYPES);
    var sub = result.subscriber();
    manager.publish(new HttpEventManager.Event("chat", 1L, Map.of("message", "keep")));
    manager.publish(new HttpEventManager.Event("chat", 2L, Map.of("message", "drop")));
    assertEquals(1L, sub.droppedCount());
    var overflow = sub.pollFrame(100);
    assertTrue(overflow.startsWith("event: overflow\n"), overflow);
    var chat = sub.pollFrame(100);
    assertTrue(chat.contains("keep"), chat);
    assertNull(sub.pollFrame(10));
  }

  @Test
  void closingSubscriberWakesBlockedPollAndStreamWritesHeartbeat() throws Exception {
    when(config.getHttpAdminEventsHeartbeatSeconds()).thenReturn(1);
    var manager = new HttpEventManager(config);
    var result = manager.subscribe(key("a", "token-a"), HttpEventManager.ALL_TYPES);
    var sub = result.subscriber();
    var out = new ByteArrayOutputStream();
    var exchange = new OpenExchange();
    var thread =
        new Thread(
            () -> {
              try {
                manager.stream(sub, exchange, out);
              } catch (Exception e) {
                throw new RuntimeException(e);
              }
            });
    thread.start();
    manager.publish(new HttpEventManager.Event("spawn", 99L, Map.of("name", "Bot")));
    Thread.sleep(1300);
    manager.unsubscribe(sub);
    thread.join(3000);
    assertFalse(thread.isAlive());
    var text = out.toString(StandardCharsets.UTF_8);
    assertTrue(text.contains(": connected\n\n"), text);
    assertTrue(text.contains("event: spawn\n"), text);
    assertTrue(text.contains(": heartbeat\n\n"), text);
    assertTrue(exchange.closed == false);
  }

  @Test
  void tpsAlertRespectsThresholdAndCooldown() throws Exception {
    var manager = new HttpEventManager(config);
    var result = manager.subscribe(key("a", "token-a"), Set.of("tps"));
    var sub = result.subscriber();

    manager.checkTps(19.5);
    assertNull(sub.pollFrame(10));
    manager.checkTps(10.0);
    var alert = sub.pollFrame(100);
    assertNotNull(alert);
    assertTrue(alert.startsWith("event: tps\n"), alert);
    assertTrue(alert.contains("\"threshold\":16.0"), alert);
    manager.checkTps(9.0);
    assertNull(sub.pollFrame(10), "second alert inside cooldown must be suppressed");
  }

  @Test
  void closingAllEndsPoll() throws Exception {
    var manager = new HttpEventManager(config);
    var sub = manager.subscribe(key("a", "token-a"), HttpEventManager.ALL_TYPES).subscriber();
    manager.closeAll();
    assertTrue(sub.isClosed());
    assertEquals(0, manager.subscriberCount());
    assertNull(sub.pollFrame(10));
  }

  private static HttpApiKey key(String name, String token) {
    return new HttpApiKey(name, token, Set.of("events"));
  }

  private static final class OpenExchange implements Exchange {
    boolean closed;

    @Override
    public String getRequestMethod() {
      return "GET";
    }

    @Override
    public URI getRequestURI() {
      return URI.create("http://localhost/events");
    }

    @Override
    public String getRequestHeader(String name) {
      return null;
    }

    @Override
    public InetSocketAddress getRemoteAddress() {
      return new InetSocketAddress("127.0.0.1", 1);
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
    public boolean isConnectionOpen() {
      return !closed;
    }

    @Override
    public void close() {
      closed = true;
    }
  }
}
