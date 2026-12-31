package io.github.endlesspixel.fakeplayer.proxy.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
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
  void aggregatorSumsAndPrunesStaleServers() {
    var aggregator = new ProxySyncProtocol.Aggregator();
    aggregator.update(new ProxySyncProtocol.Report("lobby", 3, 10), 1_000L);
    aggregator.update(new ProxySyncProtocol.Report("survival", 7, 20), 1_000L);
    aggregator.update(new ProxySyncProtocol.Report("lobby", 5, 12), 2_000L);
    assertEquals(new ProxySyncProtocol.Totals(12, 32, 44), aggregator.totals());

    assertEquals(1, aggregator.prune(10_000L, 5_000L));
    assertEquals(new ProxySyncProtocol.Totals(5, 12, 17), aggregator.totals());
    aggregator.clear();
    assertEquals(new ProxySyncProtocol.Totals(0, 0, 0), aggregator.totals());
  }
}
