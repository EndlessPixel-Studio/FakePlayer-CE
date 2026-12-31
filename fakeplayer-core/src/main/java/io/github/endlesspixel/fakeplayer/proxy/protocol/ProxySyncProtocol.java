package io.github.endlesspixel.fakeplayer.proxy.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 后端子服与代理端之间的假人数量同步协议。
 *
 * <p>纯 Java 实现, 不依赖 Bukkit / Velocity / BungeeCord API, 因此同一个 jar 里的三端入口都能安全引用。
 *
 * <ul>
 *   <li>后端 → 代理: {@code REPORT|<server>|<fakePlayers>|<realPlayers>}
 *   <li>代理 → 后端: {@code TOTAL|<fakePlayers>|<realPlayers>|<onlinePlayers>}
 * </ul>
 */
public final class ProxySyncProtocol {

  public static final String CHANNEL = "fakeplayer:proxy-sync";

  private static final String REPORT_PREFIX = "REPORT|";
  private static final String TOTAL_PREFIX = "TOTAL|";
  private static final int MAX_MESSAGE_BYTES = 4096;
  private static final int MAX_SERVER_NAME_LENGTH = 64;

  private ProxySyncProtocol() {}

  public static byte[] encode(Report report) {
    return (REPORT_PREFIX
            + sanitize(report.server())
            + "|"
            + report.fakePlayers()
            + "|"
            + report.realPlayers())
        .getBytes(StandardCharsets.UTF_8);
  }

  public static byte[] encode(Totals totals) {
    return (TOTAL_PREFIX
            + totals.fakePlayers()
            + "|"
            + totals.realPlayers()
            + "|"
            + totals.onlinePlayers())
        .getBytes(StandardCharsets.UTF_8);
  }

  public static Report decodeReport(byte[] payload) {
    if (payload == null || payload.length == 0 || payload.length > MAX_MESSAGE_BYTES) {
      return null;
    }
    var raw = new String(payload, StandardCharsets.UTF_8);
    if (!raw.startsWith(REPORT_PREFIX)) {
      return null;
    }
    var parts = raw.split("\\|", -1);
    if (parts.length != 4) {
      return null;
    }
    var server = sanitize(parts[1]);
    var fakes = parseNonNegative(parts[2]);
    var reals = parseNonNegative(parts[3]);
    if (server.isEmpty() || fakes < 0 || reals < 0) {
      return null;
    }
    return new Report(server, fakes, reals);
  }

  public static Totals decodeTotals(byte[] payload) {
    if (payload == null || payload.length == 0 || payload.length > MAX_MESSAGE_BYTES) {
      return null;
    }
    var raw = new String(payload, StandardCharsets.UTF_8);
    if (!raw.startsWith(TOTAL_PREFIX)) {
      return null;
    }
    var parts = raw.split("\\|", -1);
    if (parts.length != 4) {
      return null;
    }
    var fakes = parseNonNegative(parts[1]);
    var reals = parseNonNegative(parts[2]);
    var online = parseNonNegative(parts[3]);
    if (fakes < 0 || reals < 0 || online < 0) {
      return null;
    }
    return new Totals(fakes, reals, online);
  }

  private static int parseNonNegative(String value) {
    try {
      var parsed = Integer.parseInt(value);
      return parsed >= 0 ? parsed : -1;
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  private static String sanitize(String server) {
    var sb = new StringBuilder(Math.min(server.length(), MAX_SERVER_NAME_LENGTH));
    for (int i = 0; i < server.length() && sb.length() < MAX_SERVER_NAME_LENGTH; i++) {
      var c = server.charAt(i);
      sb.append(c == '|' || c < 0x20 || c == 0x7f ? '_' : c);
    }
    return sb.toString();
  }

  /** 后端子服上报的数据 */
  public record Report(String server, int fakePlayers, int realPlayers) {}

  /** 代理聚合后的全网数据 */
  public record Totals(int fakePlayers, int realPlayers, int onlinePlayers) {}

  /** 代理端按子服聚合, 超时未上报的子服会被剔除, 避免 offline 子服一直占着人数 */
  public static final class Aggregator {

    private final Map<String, TimedReport> reports = new ConcurrentHashMap<>();

    public Totals update(Report report, long nowMillis) {
      reports.put(report.server(), new TimedReport(report, nowMillis));
      return totals();
    }

    public boolean isEmpty() {
      return reports.isEmpty();
    }

    public Totals totals() {
      var fakes = 0;
      var reals = 0;
      for (var entry : reports.values()) {
        var report = entry.report();
        fakes += report.fakePlayers();
        reals += report.realPlayers();
      }
      return new Totals(fakes, reals, fakes + reals);
    }

    public int prune(long nowMillis, long staleMillis) {
      var before = reports.size();
      reports.entrySet().removeIf(entry -> nowMillis - entry.getValue().receivedAt() > staleMillis);
      return before - reports.size();
    }

    public void clear() {
      reports.clear();
    }

    private record TimedReport(Report report, long receivedAt) {}
  }
}
