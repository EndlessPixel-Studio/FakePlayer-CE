package io.github.endlesspixel.fakeplayer.proxy.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ProxyBatchProcessorTest {

  private static final String SECRET = "test-secret";

  private ProxySyncProtocol.Aggregator aggregator;
  private ProxyBatchMessages messages;
  private List<String> sentServers;
  private List<byte[]> sentPayloads;
  private List<String> replies;
  private ProxyBatchProcessor processor;

  @BeforeEach
  void setUp() {
    aggregator = new ProxySyncProtocol.Aggregator();
    messages = ProxyBatchMessages.forLocale(Locale.ENGLISH);
    sentServers = new ArrayList<>();
    sentPayloads = new ArrayList<>();
    replies = new ArrayList<>();
    processor =
        new ProxyBatchProcessor(
            aggregator,
            SECRET,
            (server, payload) -> {
              sentServers.add(server);
              sentPayloads.add(payload);
            });
  }

  private String handle(String... args) {
    return handle(List.of("lobby", "survival"), args);
  }

  private String handle(List<String> servers, String... args) {
    return processor.handleCommand(args, replies::add, messages, servers);
  }

  @Test
  void listShowsRosterCountsAndMissingData() {
    aggregator.updateRoster("lobby", List.of("Bot1", "Bot2"), 1_000L);
    aggregator.updateRoster("survival", List.of(), 1_000L);

    handle("list", "all");
    assertEquals(
        List.of(
            messages.listHeader(2, 2),
            messages.listEntry("lobby", 2, "Bot1, Bot2"),
            messages.listEntry("survival", 0, messages.listNone())),
        replies);

    replies.clear();
    handle("list", "lobby");
    assertEquals(
        List.of(messages.listHeader(1, 2), messages.listEntry("lobby", 2, "Bot1, Bot2")), replies);

    replies.clear();
    handle("list", "creative");
    assertEquals(List.of(messages.unknownServer("creative")), replies);

    replies.clear();
    aggregator.clear();
    handle(List.of(), "list");
    assertEquals(List.of(messages.noServers()), replies);
  }

  @Test
  void listReportsNoDataForServersWithoutRoster() {
    handle("list", "survival");
    assertEquals(List.of(messages.listHeader(1, 0), messages.listNoData("survival")), replies);
  }

  @Test
  void listIncludesRosterOnlyServersWhenConfiguredIsEmpty() {
    aggregator.updateRoster("lobby", List.of("Bot1"), 1_000L);
    handle(List.of(), "list", "all");
    assertEquals(
        List.of(messages.listHeader(1, 1), messages.listEntry("lobby", 1, "Bot1")), replies);
  }

  @Test
  void runDispatchesSignedCommandAndAggregatesResults() {
    aggregator.updateRoster("stale", List.of("Old"), 1_000L);

    var requestId = handle("run", "all", "say", "hello");
    assertNotNull(requestId);
    assertEquals(List.of("lobby", "survival"), sentServers);
    assertEquals(2, sentPayloads.size());
    for (var payload : sentPayloads) {
      var exec = ProxySyncProtocol.decodeExec(payload, SECRET);
      assertNotNull(exec);
      assertEquals(requestId, exec.requestId());
      assertEquals("say hello", exec.command());
    }
    assertTrue(replies.isEmpty());

    var first =
        ProxySyncProtocol.encodeResult(
            new ProxySyncProtocol.Result(requestId, ProxySyncProtocol.ResultStatus.DISABLED),
            SECRET);
    assertTrue(processor.handleResult("lobby", first));
    assertTrue(replies.isEmpty());

    var second =
        ProxySyncProtocol.encodeResult(
            new ProxySyncProtocol.Result(requestId, ProxySyncProtocol.ResultStatus.OK), SECRET);
    assertTrue(processor.handleResult("survival", second));
    assertEquals(
        List.of(
            messages.result("lobby", ProxySyncProtocol.ResultStatus.DISABLED),
            messages.result("survival", ProxySyncProtocol.ResultStatus.OK),
            messages.summary(2, 1, 1)),
        replies);

    replies.clear();
    processor.expire(requestId);
    assertTrue(replies.isEmpty());
  }

  @Test
  void runTimesOutServersWithoutResult() {
    var requestId = handle("run", "lobby,survival", "list");
    assertNotNull(requestId);
    var ok =
        ProxySyncProtocol.encodeResult(
            new ProxySyncProtocol.Result(requestId, ProxySyncProtocol.ResultStatus.OK), SECRET);
    processor.handleResult("lobby", ok);
    processor.expire(requestId);
    assertEquals(
        List.of(
            messages.result("lobby", ProxySyncProtocol.ResultStatus.OK),
            messages.result("survival", ProxySyncProtocol.ResultStatus.TIMEOUT),
            messages.summary(2, 1, 1)),
        replies);
  }

  @Test
  void runRejectsMissingSecretBadCommandAndUnknownServer() {
    var noSecret =
        new ProxyBatchProcessor(aggregator, " ", (server, payload) -> sentServers.add(server));
    assertNull(
        noSecret.handleCommand(
            new String[] {"run", "lobby", "list"}, replies::add, messages, List.of("lobby")));
    assertEquals(List.of(messages.secretMissing()), replies);

    replies.clear();
    assertNull(handle("run", "lobby", "/fp", "list"));
    assertEquals(List.of(messages.invalidCommand()), replies);

    replies.clear();
    assertNull(handle("run", "lobby", "list|other"));
    assertEquals(List.of(messages.invalidCommand()), replies);

    replies.clear();
    assertNull(handle("run", "creative", "list"));
    assertEquals(List.of(messages.unknownServer("creative")), replies);

    replies.clear();
    assertNull(handle(List.of(), "run", "all", "list"));
    assertEquals(List.of(messages.noServers()), replies);
    assertTrue(sentServers.isEmpty());
  }

  @Test
  void transportFailuresAreReportedImmediately() {
    var failing =
        new ProxyBatchProcessor(
            new ProxySyncProtocol.Aggregator(),
            SECRET,
            (server, payload) -> {
              throw new IllegalStateException("boom");
            });
    var requestId =
        failing.handleCommand(
            new String[] {"run", "lobby", "list"}, replies::add, messages, List.of("lobby"));
    assertNotNull(requestId);
    assertEquals(
        List.of(
            messages.result("lobby", ProxySyncProtocol.ResultStatus.ERROR),
            messages.summary(1, 0, 1)),
        replies);
  }

  @Test
  void rejectsTooManyPendingBatches() {
    String last = null;
    for (int i = 0; i < 65; i++) {
      last = handle("run", "lobby", "list");
      if (i < 64) {
        assertNotNull(last);
      }
    }
    assertNull(last);
    assertTrue(replies.contains(messages.busy()));
  }

  @Test
  void handlesRosterMessagesAndRejectsInvalidPayloads() {
    var payload =
        ProxySyncProtocol.encodeRoster(
            new ProxySyncProtocol.Roster("lobby", List.of("Bot1", "Bot2")));
    assertTrue(processor.handleRoster("lobby", payload));
    assertEquals(List.of("Bot1", "Bot2"), aggregator.roster("lobby"));
    assertFalse(processor.handleRoster("lobby", "REPORT|lobby|1|2".getBytes()));
    assertFalse(processor.handleResult("lobby", "RESULT|r1|OK|bad".getBytes()));

    var result =
        ProxySyncProtocol.encodeResult(
            new ProxySyncProtocol.Result("unknown", ProxySyncProtocol.ResultStatus.OK), SECRET);
    assertTrue(processor.handleResult("lobby", result));
  }

  @Test
  void concurrentRunsRespectPendingLimit() throws Exception {
    var concurrent = new ProxyBatchProcessor(aggregator, SECRET, (server, payload) -> {});
    var busy = new AtomicInteger();
    var accepted = new ConcurrentLinkedQueue<String>();
    var threads = 16;
    var perThread = 20;
    var start = new CountDownLatch(1);
    var pool = Executors.newFixedThreadPool(threads);
    try {
      var futures = new ArrayList<Future<?>>();
      for (int t = 0; t < threads; t++) {
        futures.add(
            pool.submit(
                () -> {
                  start.await();
                  for (int i = 0; i < perThread; i++) {
                    var id =
                        concurrent.handleCommand(
                            new String[] {"run", "lobby", "list"},
                            msg -> {
                              if (msg.equals(messages.busy())) {
                                busy.incrementAndGet();
                              }
                            },
                            messages,
                            List.of("lobby"));
                    if (id != null) {
                      accepted.add(id);
                    }
                  }
                  return null;
                }));
      }
      start.countDown();
      for (var future : futures) {
        future.get(30, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
    assertEquals(64, accepted.size());
    assertEquals(threads * perThread - 64, busy.get());
  }

  @Test
  void suggestsSubcommandsAndServers() {
    assertEquals(List.of("list", "run"), processor.suggest(new String[0], List.of("lobby")));
    assertEquals(List.of("run"), processor.suggest(new String[] {"r"}, List.of("lobby")));
    assertEquals(
        List.of("all", "lobby", "survival"),
        processor.suggest(new String[] {"run", ""}, List.of("survival", "lobby")));
    assertEquals(
        List.of("all", "lobby", "survival"),
        processor.suggest(new String[] {"list", ""}, List.of("survival", "lobby")));
    assertTrue(processor.suggest(new String[] {"run", "lobby", "x"}, List.of("lobby")).isEmpty());
  }
}
