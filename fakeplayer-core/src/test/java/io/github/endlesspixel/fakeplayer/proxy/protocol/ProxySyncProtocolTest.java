package io.github.endlesspixel.fakeplayer.proxy.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ProxySyncProtocolTest {

  @Test
  void reportRoundTrip() {
    var report = new ProxySyncProtocol.Report("lobby|1", 12, 34);
    var decoded = ProxySyncProtocol.decodeReport(ProxySyncProtocol.encode(report));
    assertNotNull(decoded);
    assertEquals("lobby_1", decoded.server());
    assertEquals(12, decoded.fakePlayers());
    assertEquals(34, decoded.realPlayers());
  }

  @Test
  void totalsRoundTrip() {
    var totals = new ProxySyncProtocol.Totals(20, 45, 65);
    var decoded = ProxySyncProtocol.decodeTotals(ProxySyncProtocol.encode(totals));
    assertNotNull(decoded);
    assertEquals(20, decoded.fakePlayers());
    assertEquals(45, decoded.realPlayers());
    assertEquals(65, decoded.onlinePlayers());
  }

  @Test
  void rejectsMalformedMessages() {
    assertNull(ProxySyncProtocol.decodeReport(new byte[0]));
    assertNull(ProxySyncProtocol.decodeReport("TOTAL|1|2|3".getBytes(StandardCharsets.UTF_8)));
    assertNull(
        ProxySyncProtocol.decodeReport("REPORT|lobby|-1|3".getBytes(StandardCharsets.UTF_8)));
    assertNull(ProxySyncProtocol.decodeReport("REPORT||1|3".getBytes(StandardCharsets.UTF_8)));
    assertNull(ProxySyncProtocol.decodeTotals("REPORT|lobby|1|3".getBytes(StandardCharsets.UTF_8)));
    assertNull(ProxySyncProtocol.decodeTotals("TOTAL|1|2".getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  void rosterRoundTripsAndEnforcesLimits() {
    var names = new ArrayList<String>();
    for (int i = 0; i < 250; i++) {
      names.add("Bot" + i);
    }
    var payload = ProxySyncProtocol.encodeRoster(new ProxySyncProtocol.Roster("lobby|1", names));
    assertNotNull(payload);
    var decoded = ProxySyncProtocol.decodeRoster(payload);
    assertNotNull(decoded);
    assertEquals("lobby_1", decoded.server());
    assertEquals(200, decoded.names().size());
    assertEquals("Bot0", decoded.names().get(0));
    assertEquals("Bot199", decoded.names().get(199));

    assertNull(ProxySyncProtocol.encodeRoster(new ProxySyncProtocol.Roster(" ", names)));
    assertNull(ProxySyncProtocol.decodeRoster(null));
    assertNull(ProxySyncProtocol.decodeRoster(new byte[0]));
    assertNull(ProxySyncProtocol.decodeRoster("ROSTER||Bot1".getBytes(StandardCharsets.UTF_8)));

    var empty =
        ProxySyncProtocol.decodeRoster(
            ProxySyncProtocol.encodeRoster(new ProxySyncProtocol.Roster("lobby", List.of())));
    assertNotNull(empty);
    assertEquals(List.of(), empty.names());
  }

  @Test
  void rosterRespectsUtf8ByteLimitForMultibyteNames() {
    var names = new ArrayList<String>();
    for (int i = 0; i < 200; i++) {
      names.add("龙".repeat(29) + String.format("%03d", i));
    }
    var payload = ProxySyncProtocol.encodeRoster(new ProxySyncProtocol.Roster("大厅", names));
    assertNotNull(payload);
    assertTrue(payload.length <= 4096, "payload must fit the protocol byte limit");
    var decoded = ProxySyncProtocol.decodeRoster(payload);
    assertNotNull(decoded);
    assertEquals("大厅", decoded.server());
    assertTrue(decoded.names().size() > 1);
    assertTrue(decoded.names().size() < names.size());
    assertEquals(names.get(0), decoded.names().get(0));
    assertTrue(decoded.names().stream().allMatch(name -> name.length() == 32));
  }

  @Test
  void signedExecAndResultRoundTripAndRejectTampering() {
    var payload = ProxySyncProtocol.encodeExec("req_1", "say hello", "s3cret");
    assertNotNull(payload);
    assertEquals(
        new ProxySyncProtocol.ExecRequest("req_1", "say hello"),
        ProxySyncProtocol.decodeExec(payload, "s3cret"));
    assertNull(ProxySyncProtocol.decodeExec(payload, "wrong"));
    assertNull(ProxySyncProtocol.decodeExec(payload, ""));

    var tampered =
        new String(payload, StandardCharsets.UTF_8)
            .replace("say hello", "say hallo")
            .getBytes(StandardCharsets.UTF_8);
    assertNull(ProxySyncProtocol.decodeExec(tampered, "s3cret"));

    assertNull(ProxySyncProtocol.encodeExec("bad id", "list", "s3cret"));
    assertNull(ProxySyncProtocol.encodeExec("req", "/fp list", "s3cret"));
    assertNull(ProxySyncProtocol.encodeExec("req", "list|other", "s3cret"));
    assertNull(ProxySyncProtocol.encodeExec("req", "list\nother", "s3cret"));
    assertNull(ProxySyncProtocol.encodeExec("req", "a".repeat(513), "s3cret"));
    assertNull(ProxySyncProtocol.encodeExec("req", "list", ""));

    for (var status : ProxySyncProtocol.ResultStatus.values()) {
      var encoded =
          ProxySyncProtocol.encodeResult(new ProxySyncProtocol.Result("req_1", status), "s3cret");
      assertNotNull(encoded);
      assertEquals(
          new ProxySyncProtocol.Result("req_1", status),
          ProxySyncProtocol.decodeResult(encoded, "s3cret"));
      assertNull(ProxySyncProtocol.decodeResult(encoded, "wrong"));
    }
    assertNull(ProxySyncProtocol.encodeResult(null, "s3cret"));
    assertNull(ProxySyncProtocol.encodeResult(new ProxySyncProtocol.Result("req", null), "s3cret"));
    assertNull(
        ProxySyncProtocol.encodeResult(
            new ProxySyncProtocol.Result("req", ProxySyncProtocol.ResultStatus.OK), ""));
    assertNull(ProxySyncProtocol.decodeResult(new byte[0], "s3cret"));
  }

  @Test
  void aggregatorTracksAndPrunesRostersIndependently() {
    var aggregator = new ProxySyncProtocol.Aggregator();
    aggregator.updateRoster("lobby", List.of("Bot1", "Bot2"), 1_000L);
    aggregator.updateRoster("survival", List.of(), 1_000L);
    assertEquals(List.of("Bot1", "Bot2"), aggregator.roster("lobby"));
    assertNotNull(aggregator.roster("survival"));
    assertEquals(0, aggregator.roster("survival").size());
    assertNull(aggregator.roster("unknown"));
    assertEquals(2, aggregator.rosters().size());
    assertEquals(Set.of("lobby", "survival"), aggregator.rosterServers());

    assertEquals(2, aggregator.prune(10_000L, 5_000L));
    assertNull(aggregator.roster("lobby"));
    assertNull(aggregator.roster("survival"));
    aggregator.updateRoster("lobby", List.of("Bot3"), 1_000L);
    aggregator.clear();
    assertNull(aggregator.roster("lobby"));
  }

  @Test
  void aggregatorSumsAndPrunesStaleServers() {
    var aggregator = new ProxySyncProtocol.Aggregator();
    aggregator.update(new ProxySyncProtocol.Report("lobby", 3, 10), 1_000L);
    aggregator.update(new ProxySyncProtocol.Report("survival", 7, 20), 1_000L);
    aggregator.update(new ProxySyncProtocol.Report("lobby", 5, 12), 4_000L);
    assertEquals(new ProxySyncProtocol.Totals(12, 32, 44), aggregator.totals());

    assertEquals(1, aggregator.prune(7_000L, 5_000L));
    assertEquals(new ProxySyncProtocol.Totals(5, 12, 17), aggregator.totals());
    aggregator.clear();
    assertEquals(new ProxySyncProtocol.Totals(0, 0, 0), aggregator.totals());
  }
}
