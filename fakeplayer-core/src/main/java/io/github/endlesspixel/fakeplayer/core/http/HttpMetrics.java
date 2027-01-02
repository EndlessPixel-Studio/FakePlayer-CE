package io.github.endlesspixel.fakeplayer.core.http;

import com.google.inject.Singleton;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 进程内 HTTP 请求计数（固定标签集合，避免按原始路径生成无限基数）。 */
@Singleton
public class HttpMetrics {

  private static final Set<String> KNOWN_PATHS =
      Set.of(
          "/list",
          "/status",
          "/info",
          "/sysinfo",
          "/events",
          "/metrics",
          "/spawn",
          "/kick",
          "/kill",
          "/respawn",
          "/say",
          "/aichat",
          "/aichat/stop",
          "/action",
          "/stop",
          "/teleport",
          "/look",
          "/hold",
          "/swap",
          "/goto",
          "/setping",
          "/sneak",
          "/sprint",
          "/reload",
          "/script/list",
          "/script/run",
          "/cmd",
          "/kickall",
          "/killall",
          "/sayall");

  private static volatile HttpMetrics current;

  private final Map<RequestKey, LongAdder> requests = new ConcurrentHashMap<>();

  public HttpMetrics() {
    current = this;
  }

  public static @Nullable HttpMetrics current() {
    return current;
  }

  public void recordRequest(@Nullable String method, @Nullable String path, int status) {
    var normalizedMethod = normalizeMethod(method);
    var normalizedPath = normalizePath(path);
    var key = new RequestKey(normalizedMethod, normalizedPath, status);
    requests.computeIfAbsent(key, ignored -> new LongAdder()).increment();
  }

  public long totalRequests() {
    long total = 0L;
    for (var adder : requests.values()) {
      total += adder.sum();
    }
    return total;
  }

  public @NotNull List<RequestCount> snapshot() {
    var snapshot = new ArrayList<RequestCount>(requests.size());
    for (var entry : requests.entrySet()) {
      var sum = entry.getValue().sum();
      if (sum > 0) {
        var key = entry.getKey();
        snapshot.add(new RequestCount(key.method(), key.path(), key.status(), sum));
      }
    }
    snapshot.sort(
        java.util.Comparator.comparing(RequestCount::path)
            .thenComparing(RequestCount::method)
            .thenComparingInt(RequestCount::status));
    return List.copyOf(snapshot);
  }

  static @NotNull String normalizeMethod(@Nullable String method) {
    if (method == null) {
      return "OTHER";
    }
    var upper = method.trim().toUpperCase(Locale.ROOT);
    return switch (upper) {
      case "GET", "POST", "OPTIONS", "HEAD", "PUT", "DELETE", "PATCH" -> upper;
      default -> "OTHER";
    };
  }

  static @NotNull String normalizePath(@Nullable String path) {
    if (path == null || path.isEmpty()) {
      return "/other";
    }
    return KNOWN_PATHS.contains(path) ? path : "/other";
  }

  public record RequestCount(
      @NotNull String method, @NotNull String path, int status, long count) {}

  private record RequestKey(@NotNull String method, @NotNull String path, int status) {}
}
