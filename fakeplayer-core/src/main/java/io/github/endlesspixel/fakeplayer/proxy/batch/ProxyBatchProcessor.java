package io.github.endlesspixel.fakeplayer.proxy.batch;

import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** 代理端批量命令的纯 Java 核心: 解析命令、跟踪请求并按子服汇总回执。 */
public final class ProxyBatchProcessor {

  public static final int RESULT_TIMEOUT_SECONDS = 5;
  private static final int MAX_PENDING = 64;

  public interface ProxyBatchTransport {
    void send(String server, byte[] payload);
  }

  public interface ProxyBatchReply {
    void send(String message);
  }

  private final ProxySyncProtocol.Aggregator aggregator;
  private final ProxyBatchTransport transport;
  private final String secret;
  private final AtomicLong sequence = new AtomicLong();
  private final Map<String, PendingBatch> pending = new ConcurrentHashMap<>();

  public ProxyBatchProcessor(
      ProxySyncProtocol.Aggregator aggregator, String secret, ProxyBatchTransport transport) {
    this.aggregator = aggregator;
    this.secret = secret == null ? "" : secret.trim();
    this.transport = transport;
  }

  /**
   * 处理一条 /fpbatch 命令。
   *
   * @return 发起批量 run 时返回请求 ID, 调用方需在 {@link #RESULT_TIMEOUT_SECONDS} 秒后调用 {@link #expire(String)};
   *     其他情况返回 {@code null}
   */
  public String handleCommand(
      String[] args,
      ProxyBatchReply reply,
      ProxyBatchMessages messages,
      Collection<String> configuredServers) {
    if (args == null || args.length == 0) {
      reply.send(messages.usage());
      return null;
    }
    var sub = args[0].toLowerCase(Locale.ROOT);
    if (sub.equals("list")) {
      handleList(args, reply, messages, configuredServers);
      return null;
    }
    if (sub.equals("run")) {
      if (args.length < 3) {
        reply.send(messages.usage());
        return null;
      }
      return handleRun(args, reply, messages, configuredServers);
    }
    reply.send(messages.usage());
    return null;
  }

  /** 接收代理通道上的名单上报; 不是有效名单消息时返回 false, 交给结果/数量解码继续判断。 */
  public boolean handleRoster(String server, byte[] payload) {
    var roster = ProxySyncProtocol.decodeRoster(payload);
    if (roster == null) {
      return false;
    }
    aggregator.updateRoster(server, roster.names(), System.currentTimeMillis());
    return true;
  }

  /** 接收入站指令回执。 */
  public boolean handleResult(String server, byte[] payload) {
    var result = ProxySyncProtocol.decodeResult(payload, secret);
    if (result == null) {
      return false;
    }
    List<String> lines;
    ProxyBatchReply reply;
    synchronized (this) {
      var batch = pending.get(result.requestId());
      if (batch == null) {
        return true;
      }
      var target = batch.matchTarget(server);
      if (target == null || batch.results.containsKey(target)) {
        return true;
      }
      batch.results.put(target, result.status());
      if (batch.results.size() < batch.targets.size()) {
        return true;
      }
      pending.remove(result.requestId());
      lines = formatCompletion(batch);
      reply = batch.reply;
    }
    emit(reply, lines);
    return true;
  }

  /** 超时后把尚未回执的子服记为 TIMEOUT 并输出汇总。 */
  public void expire(String requestId) {
    List<String> lines;
    ProxyBatchReply reply;
    synchronized (this) {
      var batch = pending.remove(requestId);
      if (batch == null) {
        return;
      }
      for (var target : batch.targets) {
        batch.results.putIfAbsent(target, ProxySyncProtocol.ResultStatus.TIMEOUT);
      }
      lines = formatCompletion(batch);
      reply = batch.reply;
    }
    emit(reply, lines);
  }

  public List<String> suggest(String[] args, Collection<String> configuredServers) {
    if (args == null || args.length == 0) {
      return List.of("list", "run");
    }
    var last = args[args.length - 1].toLowerCase(Locale.ROOT);
    if (args.length == 1) {
      return filter(List.of("list", "run"), last);
    }
    var sub = args[0].toLowerCase(Locale.ROOT);
    if ((sub.equals("list") || sub.equals("run")) && args.length == 2) {
      var targets = new ArrayList<String>();
      targets.add("all");
      var names = new ArrayList<>(allServerNames(configuredServers));
      names.sort(String.CASE_INSENSITIVE_ORDER);
      targets.addAll(names);
      return filter(targets, last);
    }
    return List.of();
  }

  private void handleList(
      String[] args,
      ProxyBatchReply reply,
      ProxyBatchMessages messages,
      Collection<String> configuredServers) {
    var allServers = allServerNames(configuredServers);
    if (allServers.isEmpty()) {
      reply.send(messages.noServers());
      return;
    }
    List<String> selected;
    if (args.length < 2 || isAll(args[1])) {
      selected = new ArrayList<>(allServers);
    } else {
      var resolution = resolveTargets(args[1], allServers);
      if (resolution.unknown() != null) {
        reply.send(messages.unknownServer(resolution.unknown()));
        return;
      }
      selected = resolution.targets();
    }
    if (selected.isEmpty()) {
      reply.send(messages.noServers());
      return;
    }
    var totalFakes = 0;
    for (var server : selected) {
      var names = aggregator.roster(server);
      if (names != null) {
        totalFakes += names.size();
      }
    }
    reply.send(messages.listHeader(selected.size(), totalFakes));
    for (var server : selected) {
      var names = aggregator.roster(server);
      if (names == null) {
        reply.send(messages.listNoData(server));
      } else {
        var text = names.isEmpty() ? messages.listNone() : String.join(", ", names);
        reply.send(messages.listEntry(server, names.size(), text));
      }
    }
  }

  private String handleRun(
      String[] args,
      ProxyBatchReply reply,
      ProxyBatchMessages messages,
      Collection<String> configuredServers) {
    if (!hasSecret()) {
      reply.send(messages.secretMissing());
      return null;
    }
    var allServers = configuredServerNames(configuredServers);
    var resolution = resolveTargets(args[1], allServers);
    if (resolution.unknown() != null) {
      reply.send(messages.unknownServer(resolution.unknown()));
      return null;
    }
    var targets = resolution.targets();
    if (targets.isEmpty()) {
      reply.send(messages.noServers());
      return null;
    }
    var command = joinArgs(args, 2);
    var requestId = nextRequestId();
    var payload = ProxySyncProtocol.encodeExec(requestId, command, secret);
    if (payload == null) {
      reply.send(messages.invalidCommand());
      return null;
    }
    PendingBatch batch;
    // 与 handleResult/expire 同一把锁, 保证并发 /fpbatch run 时 MAX_PENDING 真正生效
    synchronized (this) {
      if (pending.size() >= MAX_PENDING) {
        batch = null;
      } else {
        batch = new PendingBatch(requestId, reply, messages, targets);
        pending.put(requestId, batch);
      }
    }
    if (batch == null) {
      reply.send(messages.busy());
      return null;
    }
    for (var target : targets) {
      try {
        transport.send(target, payload);
      } catch (RuntimeException e) {
        recordFailure(requestId, target);
      }
    }
    return requestId;
  }

  private void recordFailure(String requestId, String target) {
    List<String> lines = null;
    ProxyBatchReply reply = null;
    synchronized (this) {
      var batch = pending.get(requestId);
      if (batch == null || batch.results.containsKey(target)) {
        return;
      }
      batch.results.put(target, ProxySyncProtocol.ResultStatus.ERROR);
      if (batch.results.size() == batch.targets.size()) {
        pending.remove(requestId);
        lines = formatCompletion(batch);
        reply = batch.reply;
      }
    }
    if (lines != null) {
      emit(reply, lines);
    }
  }

  private List<String> formatCompletion(PendingBatch batch) {
    var lines = new ArrayList<String>(batch.targets.size() + 1);
    var succeeded = 0;
    for (var target : batch.targets) {
      var status = batch.results.getOrDefault(target, ProxySyncProtocol.ResultStatus.TIMEOUT);
      if (status == ProxySyncProtocol.ResultStatus.OK) {
        succeeded++;
      }
      lines.add(batch.messages.result(target, status));
    }
    lines.add(
        batch.messages.summary(batch.targets.size(), succeeded, batch.targets.size() - succeeded));
    return lines;
  }

  private static void emit(ProxyBatchReply reply, List<String> lines) {
    for (var line : lines) {
      reply.send(line);
    }
  }

  private boolean hasSecret() {
    return !secret.isBlank();
  }

  private String nextRequestId() {
    return "r" + Long.toHexString(System.nanoTime()) + "-" + sequence.incrementAndGet();
  }

  private static boolean isAll(String value) {
    return value.equalsIgnoreCase("all") || value.equals("*");
  }

  private static LinkedHashSet<String> configuredServerNames(Collection<String> configuredServers) {
    var names = new LinkedHashSet<String>();
    if (configuredServers != null) {
      for (var server : configuredServers) {
        if (server != null && !server.isBlank()) {
          names.add(server);
        }
      }
    }
    return names;
  }

  private LinkedHashSet<String> allServerNames(Collection<String> configuredServers) {
    var names = configuredServerNames(configuredServers);
    names.addAll(aggregator.rosters().keySet());
    return names;
  }

  private static Resolution resolveTargets(String spec, Collection<String> allServers) {
    if (spec == null || spec.isBlank()) {
      return new Resolution(List.of(), "");
    }
    if (isAll(spec)) {
      return new Resolution(List.copyOf(allServers), null);
    }
    var targets = new ArrayList<String>();
    var seen = new LinkedHashSet<String>();
    for (var raw : spec.split(",", -1)) {
      var name = raw.trim();
      if (name.isEmpty()) {
        continue;
      }
      var matched = matchServer(name, allServers);
      if (matched == null) {
        return new Resolution(List.of(), name);
      }
      if (seen.add(matched.toLowerCase(Locale.ROOT))) {
        targets.add(matched);
      }
    }
    return new Resolution(List.copyOf(targets), null);
  }

  private static String matchServer(String name, Collection<String> servers) {
    for (var server : servers) {
      if (server.equalsIgnoreCase(name)) {
        return server;
      }
    }
    return null;
  }

  private static String joinArgs(String[] args, int from) {
    var sb = new StringBuilder();
    for (int i = from; i < args.length; i++) {
      if (i > from) {
        sb.append(' ');
      }
      sb.append(args[i]);
    }
    return sb.toString();
  }

  private static List<String> filter(List<String> options, String prefix) {
    var result = new ArrayList<String>();
    for (var option : options) {
      if (option.toLowerCase(Locale.ROOT).startsWith(prefix)) {
        result.add(option);
      }
    }
    return result;
  }

  private record Resolution(List<String> targets, String unknown) {}

  private static final class PendingBatch {
    private final String requestId;
    private final ProxyBatchReply reply;
    private final ProxyBatchMessages messages;
    private final List<String> targets;
    private final Map<String, ProxySyncProtocol.ResultStatus> results = new LinkedHashMap<>();

    private PendingBatch(
        String requestId,
        ProxyBatchReply reply,
        ProxyBatchMessages messages,
        List<String> targets) {
      this.requestId = requestId;
      this.reply = reply;
      this.messages = messages;
      this.targets = targets;
    }

    private String matchTarget(String server) {
      for (var target : targets) {
        if (target.equalsIgnoreCase(server)) {
          return target;
        }
      }
      return null;
    }
  }
}
