package io.github.endlesspixel.fakeplayer.proxy.protocol;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 后端子服与代理端之间的假人同步与批量管理协议。
 *
 * <p>纯 Java 实现, 不依赖 Bukkit / Velocity / BungeeCord API, 因此同一个 jar 里的三端入口都能安全引用。
 *
 * <ul>
 *   <li>后端 → 代理: {@code REPORT|<server>|<fakePlayers>|<realPlayers>}
 *   <li>代理 → 后端: {@code TOTAL|<fakePlayers>|<realPlayers>|<onlinePlayers>}
 *   <li>后端 → 代理: {@code ROSTER|<server>|<name1>,<name2>,...}
 *   <li>代理 → 后端: {@code EXEC|<requestId>|<command>|<hmac>}
 *   <li>后端 → 代理: {@code RESULT|<requestId>|<status>|<hmac>}
 * </ul>
 */
public final class ProxySyncProtocol {

  public static final String CHANNEL = "fakeplayer:proxy-sync";

  private static final String REPORT_PREFIX = "REPORT|";
  private static final String TOTAL_PREFIX = "TOTAL|";
  private static final String ROSTER_PREFIX = "ROSTER|";
  private static final String EXEC_PREFIX = "EXEC|";
  private static final String RESULT_PREFIX = "RESULT|";
  private static final int MAX_MESSAGE_BYTES = 4096;
  private static final int MAX_SERVER_NAME_LENGTH = 64;
  private static final int MAX_REQUEST_ID_LENGTH = 64;
  private static final int MAX_COMMAND_LENGTH = 512;
  private static final int MAX_ROSTER_NAMES = 200;
  private static final int MAX_NAME_LENGTH = 32;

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

  /** 编码假人名单; 超过单条插件消息上限时按顺序截断, 不会发出半截消息。 */
  public static byte[] encodeRoster(Roster roster) {
    var server = sanitize(roster.server());
    if (server.isBlank()) {
      return null;
    }
    var body = new StringBuilder(ROSTER_PREFIX).append(server).append('|');
    var usedBytes = body.toString().getBytes(StandardCharsets.UTF_8).length;
    var added = 0;
    for (var raw : roster.names()) {
      if (added >= MAX_ROSTER_NAMES) {
        break;
      }
      var name = sanitizeName(raw);
      if (name.isEmpty()) {
        continue;
      }
      // decodeRoster 按 UTF-8 字节数校验上限, 这里也必须按字节而不是字符计数, 否则多字节名称会让整份名单被拒收
      var extra = (added == 0 ? 0 : 1) + name.getBytes(StandardCharsets.UTF_8).length;
      if (usedBytes + extra > MAX_MESSAGE_BYTES) {
        break;
      }
      if (added > 0) {
        body.append(',');
      }
      body.append(name);
      usedBytes += extra;
      added++;
    }
    return body.toString().getBytes(StandardCharsets.UTF_8);
  }

  public static byte[] encodeExec(String requestId, String command, String secret) {
    if (secret == null || secret.isBlank() || !isValidRequestId(requestId)) {
      return null;
    }
    var cleanCommand = validateCommand(command);
    if (cleanCommand == null) {
      return null;
    }
    var body = EXEC_PREFIX + requestId + '|' + cleanCommand;
    return (body + '|' + sign(secret, body)).getBytes(StandardCharsets.UTF_8);
  }

  public static byte[] encodeResult(Result result, String secret) {
    if (result == null
        || result.status() == null
        || secret == null
        || secret.isBlank()
        || !isValidRequestId(result.requestId())) {
      return null;
    }
    var body = RESULT_PREFIX + result.requestId() + '|' + result.status().name();
    return (body + '|' + sign(secret, body)).getBytes(StandardCharsets.UTF_8);
  }

  public static Report decodeReport(byte[] payload) {
    if (!isUsable(payload)) {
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
    if (!isUsable(payload)) {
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

  public static Roster decodeRoster(byte[] payload) {
    if (!isUsable(payload)) {
      return null;
    }
    var raw = new String(payload, StandardCharsets.UTF_8);
    if (!raw.startsWith(ROSTER_PREFIX)) {
      return null;
    }
    var parts = raw.split("\\|", -1);
    if (parts.length != 3) {
      return null;
    }
    var server = sanitize(parts[1]);
    if (server.isBlank()) {
      return null;
    }
    var names = new ArrayList<String>();
    if (!parts[2].isEmpty()) {
      for (var rawName : parts[2].split(",", -1)) {
        if (names.size() >= MAX_ROSTER_NAMES) {
          break;
        }
        var name = sanitizeName(rawName);
        if (!name.isEmpty()) {
          names.add(name);
        }
      }
    }
    return new Roster(server, List.copyOf(names));
  }

  public static ExecRequest decodeExec(byte[] payload, String secret) {
    if (!isUsable(payload) || secret == null || secret.isBlank()) {
      return null;
    }
    var raw = new String(payload, StandardCharsets.UTF_8);
    if (!raw.startsWith(EXEC_PREFIX)) {
      return null;
    }
    var parts = raw.split("\\|", -1);
    if (parts.length != 4) {
      return null;
    }
    var requestId = parts[1];
    var command = parts[2];
    if (!isValidRequestId(requestId) || validateCommand(command) == null) {
      return null;
    }
    var body = EXEC_PREFIX + requestId + '|' + command;
    if (!verify(secret, body, parts[3])) {
      return null;
    }
    return new ExecRequest(requestId, command);
  }

  public static Result decodeResult(byte[] payload, String secret) {
    if (!isUsable(payload) || secret == null || secret.isBlank()) {
      return null;
    }
    var raw = new String(payload, StandardCharsets.UTF_8);
    if (!raw.startsWith(RESULT_PREFIX)) {
      return null;
    }
    var parts = raw.split("\\|", -1);
    if (parts.length != 4) {
      return null;
    }
    var requestId = parts[1];
    if (!isValidRequestId(requestId)) {
      return null;
    }
    final ResultStatus status;
    try {
      status = ResultStatus.valueOf(parts[2]);
    } catch (IllegalArgumentException e) {
      return null;
    }
    var body = RESULT_PREFIX + requestId + '|' + status.name();
    if (!verify(secret, body, parts[3])) {
      return null;
    }
    return new Result(requestId, status);
  }

  private static boolean isUsable(byte[] payload) {
    return payload != null && payload.length > 0 && payload.length <= MAX_MESSAGE_BYTES;
  }

  private static int parseNonNegative(String value) {
    try {
      var parsed = Integer.parseInt(value);
      return parsed >= 0 ? parsed : -1;
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  private static boolean isValidRequestId(String requestId) {
    if (requestId == null || requestId.isEmpty() || requestId.length() > MAX_REQUEST_ID_LENGTH) {
      return false;
    }
    for (int i = 0; i < requestId.length(); i++) {
      var c = requestId.charAt(i);
      if (!(Character.isLetterOrDigit(c) || c == '_' || c == '-')) {
        return false;
      }
    }
    return true;
  }

  private static String validateCommand(String command) {
    if (command == null) {
      return null;
    }
    var clean = command.trim();
    if (clean.isEmpty() || clean.length() > MAX_COMMAND_LENGTH || clean.startsWith("/")) {
      return null;
    }
    for (int i = 0; i < clean.length(); i++) {
      var c = clean.charAt(i);
      if (c == '|' || c < 0x20 || c == 0x7f) {
        return null;
      }
    }
    return clean;
  }

  private static String sign(String secret, String body) {
    try {
      var mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("HmacSHA256 is unavailable", e);
    }
  }

  private static boolean verify(String secret, String body, String signature) {
    if (signature == null || signature.length() != 64) {
      return false;
    }
    var expected = sign(secret, body).getBytes(StandardCharsets.US_ASCII);
    var actual = signature.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
    return MessageDigest.isEqual(expected, actual);
  }

  private static String sanitize(String server) {
    if (server == null) {
      return "";
    }
    var sb = new StringBuilder(Math.min(server.length(), MAX_SERVER_NAME_LENGTH));
    for (int i = 0; i < server.length() && sb.length() < MAX_SERVER_NAME_LENGTH; i++) {
      var c = server.charAt(i);
      sb.append(c == '|' || c < 0x20 || c == 0x7f ? '_' : c);
    }
    return sb.toString();
  }

  private static String sanitizeName(String name) {
    if (name == null) {
      return "";
    }
    var trimmed = name.trim();
    var sb = new StringBuilder(Math.min(trimmed.length(), MAX_NAME_LENGTH));
    for (int i = 0; i < trimmed.length() && sb.length() < MAX_NAME_LENGTH; i++) {
      var c = trimmed.charAt(i);
      sb.append(c == ',' || c == '|' || c < 0x20 || c == 0x7f ? '_' : c);
    }
    return sb.toString();
  }

  /** 后端子服上报的数据 */
  public record Report(String server, int fakePlayers, int realPlayers) {}

  /** 代理聚合后的全网数据 */
  public record Totals(int fakePlayers, int realPlayers, int onlinePlayers) {}

  /** 后端子服上报的假人名单 */
  public record Roster(String server, List<String> names) {}

  /** 代理发给后端的已签名命令请求 */
  public record ExecRequest(String requestId, String command) {}

  public enum ResultStatus {
    OK,
    FAILED,
    DISABLED,
    ERROR,
    TIMEOUT
  }

  /** 后端回给代理的命令执行结果 */
  public record Result(String requestId, ResultStatus status) {}

  /** 代理端按子服聚合, 超时未上报的子服会被剔除, 避免 offline 子服一直占着人数 */
  public static final class Aggregator {

    private final Map<String, TimedReport> reports = new ConcurrentHashMap<>();
    private final Map<String, TimedRoster> rosters = new ConcurrentHashMap<>();

    public Totals update(Report report, long nowMillis) {
      reports.put(report.server(), new TimedReport(report, nowMillis));
      return totals();
    }

    public void updateRoster(String server, List<String> names, long nowMillis) {
      var clean = sanitize(server);
      if (clean.isBlank() || names == null) {
        return;
      }
      rosters.put(clean, new TimedRoster(List.copyOf(names), nowMillis));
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

    /** 未收到名单上报时返回 {@code null}, 已上报但为空时返回空列表。 */
    public List<String> roster(String server) {
      var timed = rosters.get(server);
      return timed == null ? null : timed.names();
    }

    public Map<String, List<String>> rosters() {
      var copy = new TreeMap<String, List<String>>();
      rosters.forEach((server, timed) -> copy.put(server, timed.names()));
      return Collections.unmodifiableMap(copy);
    }

    public Set<String> rosterServers() {
      return Set.copyOf(rosters.keySet());
    }

    public int prune(long nowMillis, long staleMillis) {
      var before = reports.size() + rosters.size();
      reports.entrySet().removeIf(entry -> nowMillis - entry.getValue().receivedAt() > staleMillis);
      rosters.entrySet().removeIf(entry -> nowMillis - entry.getValue().receivedAt() > staleMillis);
      return before - reports.size() - rosters.size();
    }

    public void clear() {
      reports.clear();
      rosters.clear();
    }

    private record TimedReport(Report report, long receivedAt) {}

    private record TimedRoster(List<String> names, long receivedAt) {}
  }
}
