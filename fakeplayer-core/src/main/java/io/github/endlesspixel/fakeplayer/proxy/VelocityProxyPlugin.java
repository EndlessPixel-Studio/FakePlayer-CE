package io.github.endlesspixel.fakeplayer.proxy;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyPingEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.ServerPing;
import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import java.time.Duration;
import java.util.logging.Logger;

/**
 * Velocity 代理端入口, 与后端共用同一个 jar。
 *
 * <p>只引用 Velocity API 与纯 Java 协议类, 代理端加载时不会触发 Bukkit 相关类。
 */
@Plugin(
    id = "fakeplayer-ce",
    name = "FakePlayer-CE",
    authors = {"EndlessPixel"})
public final class VelocityProxyPlugin {

  private static final long STALE_MILLIS = 30_000L;
  private static final long BROADCAST_SECONDS = 5L;

  private final ProxyServer server;
  private final Logger logger;
  private final ProxySyncProtocol.Aggregator aggregator = new ProxySyncProtocol.Aggregator();
  private final MinecraftChannelIdentifier channel =
      MinecraftChannelIdentifier.from(ProxySyncProtocol.CHANNEL);

  @Inject
  public VelocityProxyPlugin(ProxyServer server, Logger logger) {
    this.server = server;
    this.logger = logger;

    server.getChannelRegistrar().register(channel);
    server.getEventManager().register(this, new Events());
    server
        .getScheduler()
        .buildTask(this, this::broadcastAndPrune)
        .repeat(Duration.ofSeconds(BROADCAST_SECONDS))
        .schedule();
    logger.info("Proxy sync enabled on channel " + ProxySyncProtocol.CHANNEL);
  }

  private void broadcastAndPrune() {
    if (aggregator.prune(System.currentTimeMillis(), STALE_MILLIS) > 0) {
      broadcast();
    }
  }

  private void broadcast() {
    var payload = ProxySyncProtocol.encode(aggregator.totals());
    for (var target : server.getAllServers()) {
      target.sendPluginMessage(channel, payload);
    }
  }

  private final class Events {

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
      if (!channel.equals(event.getIdentifier())
          || !(event.getSource() instanceof ServerConnection connection)) {
        return;
      }
      event.setResult(PluginMessageEvent.ForwardResult.handled());
      var report = ProxySyncProtocol.decodeReport(event.getData());
      if (report == null) {
        return;
      }
      var serverName =
          connection.getServerInfo() == null
              ? report.server()
              : connection.getServerInfo().getName();
      aggregator.update(
          new ProxySyncProtocol.Report(serverName, report.fakePlayers(), report.realPlayers()),
          System.currentTimeMillis());
      broadcast();
    }

    @Subscribe
    public void onProxyPing(ProxyPingEvent event) {
      var ping = event.getPing();
      var totals = aggregator.totals();
      if (totals.onlinePlayers() == 0) {
        return;
      }
      var max =
          Math.max(
              ping.getPlayers().map(ServerPing.Players::getMax).orElse(0), totals.onlinePlayers());
      event.setPing(
          ping.asBuilder().onlinePlayers(totals.onlinePlayers()).maximumPlayers(max).build());
    }
  }
}
