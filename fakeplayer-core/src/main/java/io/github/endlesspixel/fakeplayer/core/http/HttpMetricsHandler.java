package io.github.endlesspixel.fakeplayer.core.http;

import io.github.endlesspixel.fakeplayer.core.manager.AutoScheduleManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import java.lang.management.ManagementFactory;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 生成 Prometheus 文本格式的 /metrics 响应。 */
final class HttpMetricsHandler {

  private final FakeplayerManager manager;
  private final ActionManager actionManager;
  private final HttpEventManager events;
  private final HttpMetrics metrics;
  private final @Nullable AutoScheduleManager scheduleManager;

  HttpMetricsHandler(
      @NotNull FakeplayerManager manager,
      @NotNull ActionManager actionManager,
      @NotNull HttpEventManager events,
      @NotNull HttpMetrics metrics,
      @Nullable AutoScheduleManager scheduleManager) {
    this.manager = manager;
    this.actionManager = actionManager;
    this.events = events;
    this.metrics = metrics;
    this.scheduleManager = scheduleManager;
  }

  @NotNull
  String render() {
    var out = new StringBuilder(4096);
    var onlineFakes = 0;
    try {
      onlineFakes = manager.getSize();
    } catch (RuntimeException ignored) {
    }

    gauge(out, "fakeplayer_fakeplayers_online", "Currently online fake players", onlineFakes);
    gauge(
        out,
        "fakeplayer_fakeplayers_spawned_total",
        "Total fake players spawned since startup",
        events.spawnedTotal());
    try {
      int onlinePlayers = 0;
      var server = Bukkit.getServer();
      if (server != null) {
        for (Player player : server.getOnlinePlayers()) {
          if (manager.isNotFake(player)) {
            onlinePlayers++;
          }
        }
      }
      gauge(out, "fakeplayer_real_players_online", "Currently online real players", onlinePlayers);
    } catch (RuntimeException e) {
      gauge(out, "fakeplayer_real_players_online", "Currently online real players", 0);
    }
    try {
      var tps = Bukkit.getServer() == null ? null : Bukkit.getServer().getTPS();
      var value = tps == null || tps.length == 0 || !Double.isFinite(tps[0]) ? 20D : tps[0];
      gauge(out, "fakeplayer_tps", "Server TPS (1 minute average)", value);
    } catch (RuntimeException e) {
      gauge(out, "fakeplayer_tps", "Server TPS (1 minute average)", 20D);
    }

    renderSchedule(out);
    renderActions(out);
    renderSse(out);
    renderHttp(out);
    renderJvm(out);
    return out.toString();
  }

  private void renderSchedule(@NotNull StringBuilder out) {
    boolean enabled = false;
    int scheduled = 0;
    int target = 0;
    double tps = 20D;
    int tpsReduction = 0;
    int interval = 0;
    int batch = 0;
    String setting = "";
    String scene = "";
    String profile = "";
    if (scheduleManager != null) {
      try {
        var status = scheduleManager.status();
        enabled = status.enabled();
        scheduled = status.scheduled();
        target = status.target();
        tps = status.tps();
        tpsReduction = status.tpsReduction();
        interval = status.intervalSeconds();
        batch = status.batchSize();
        setting = status.sceneSetting();
        scene = status.resolvedScene();
        profile = status.profile() == null ? "" : status.profile();
      } catch (RuntimeException ignored) {
      }
    }
    gauge(
        out,
        "fakeplayer_auto_schedule_enabled",
        "Whether auto schedule is enabled",
        enabled ? 1 : 0);
    gauge(out, "fakeplayer_auto_schedule_scheduled", "Scheduled automatic fake players", scheduled);
    gauge(out, "fakeplayer_auto_schedule_target", "Target automatic fake players", target);
    gauge(out, "fakeplayer_auto_schedule_tps", "TPS used by auto schedule", tps);
    gauge(out, "fakeplayer_auto_schedule_tps_reduction", "TPS adaptive reduction", tpsReduction);
    gauge(
        out,
        "fakeplayer_auto_schedule_interval_seconds",
        "Auto schedule interval seconds",
        interval);
    gauge(out, "fakeplayer_auto_schedule_batch_size", "Auto schedule batch size", batch);
    out.append("# HELP fakeplayer_auto_schedule_info Current auto schedule scene\n");
    out.append("# TYPE fakeplayer_auto_schedule_info gauge\n");
    out.append("fakeplayer_auto_schedule_info{setting=\"")
        .append(escape(setting))
        .append("\",scene=\"")
        .append(escape(scene))
        .append("\",profile=\"")
        .append(escape(profile))
        .append("\"} 1\n");
  }

  private void renderActions(@NotNull StringBuilder out) {
    int active = 0;
    try {
      active = actionManager.activeActionCount();
    } catch (RuntimeException ignored) {
    }
    gauge(out, "fakeplayer_actions_active", "Currently active fake player actions", active);
    int limit = 0;
    int used = 0;
    long deferred = 0L;
    try {
      limit = actionManager.tickBudgetLimit();
      used = actionManager.tickBudgetUsed();
      deferred = actionManager.tickBudgetDeferredTotal();
    } catch (RuntimeException ignored) {
    }
    gauge(
        out,
        "fakeplayer_action_tick_budget_limit",
        "Per-tick action execution limit (0 = unlimited)",
        limit);
    gauge(out, "fakeplayer_action_tick_budget_used", "Action slots used in the current tick", used);
    counter(
        out,
        "fakeplayer_action_tick_budget_deferred_total",
        "Action executions deferred due to tick budget",
        deferred);
  }

  private void renderSse(@NotNull StringBuilder out) {
    gauge(out, "fakeplayer_sse_connections", "Current SSE connections", events.subscriberCount());
    gauge(
        out,
        "fakeplayer_sse_connections_peak",
        "Peak SSE connections since startup",
        events.peakSubscribers());
    gauge(
        out,
        "fakeplayer_sse_connections_max",
        "Configured maximum SSE connections",
        events.maxConnectionsPublic());
    counter(
        out,
        "fakeplayer_sse_events_published_total",
        "Total SSE events published",
        events.publishedTotal());
    counter(
        out,
        "fakeplayer_sse_events_dropped_total",
        "Total SSE events dropped due to full subscriber queues",
        events.droppedEventsTotal());
  }

  private void renderHttp(@NotNull StringBuilder out) {
    out.append("# HELP fakeplayer_http_requests_total Total HTTP admin API requests\n");
    out.append("# TYPE fakeplayer_http_requests_total counter\n");
    for (var sample : metrics.snapshot()) {
      out.append("fakeplayer_http_requests_total{method=\"")
          .append(sample.method())
          .append("\",path=\"")
          .append(escape(sample.path()))
          .append("\",status=\"")
          .append(sample.status())
          .append("\"} ")
          .append(sample.count())
          .append('\n');
    }
  }

  private void renderJvm(@NotNull StringBuilder out) {
    try {
      var memory = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
      gauge(
          out, "fakeplayer_jvm_memory_used_bytes", "JVM heap memory used bytes", memory.getUsed());
      gauge(
          out,
          "fakeplayer_jvm_memory_committed_bytes",
          "JVM heap memory committed bytes",
          memory.getCommitted());
      gauge(out, "fakeplayer_jvm_memory_max_bytes", "JVM heap memory max bytes", memory.getMax());
      gauge(
          out,
          "fakeplayer_jvm_threads",
          "Live JVM thread count",
          ManagementFactory.getThreadMXBean().getThreadCount());
    } catch (RuntimeException ignored) {
    }
  }

  private static void gauge(StringBuilder out, String name, String help, Number value) {
    out.append("# HELP ").append(name).append(' ').append(help).append('\n');
    out.append("# TYPE ").append(name).append(" gauge\n");
    out.append(name).append(' ').append(format(value)).append('\n');
  }

  private static void counter(StringBuilder out, String name, String help, Number value) {
    out.append("# HELP ").append(name).append(' ').append(help).append('\n');
    out.append("# TYPE ").append(name).append(" counter\n");
    out.append(name).append(' ').append(format(value)).append('\n');
  }

  private static String format(Number value) {
    if (value instanceof Double || value instanceof Float) {
      double d = value.doubleValue();
      if (!Double.isFinite(d)) {
        return "0";
      }
      return String.format(Locale.ROOT, "%.3f", d);
    }
    return Long.toString(value.longValue());
  }

  private static String escape(String value) {
    return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
  }
}
