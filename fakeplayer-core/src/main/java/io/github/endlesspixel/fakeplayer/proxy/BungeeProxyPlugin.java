package io.github.endlesspixel.fakeplayer.proxy;

import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import java.util.concurrent.TimeUnit;
import net.md_5.bungee.api.ServerPing;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.event.ProxyPingEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.event.EventHandler;

/**
 * BungeeCord / Waterfall 代理端入口, 与后端共用同一个 jar。
 *
 * <p>只引用 BungeeCord API 与纯 Java 协议类, 代理端加载时不会触发 Bukkit 相关类。
 */
public final class BungeeProxyPlugin extends Plugin {

  private static final long STALE_MILLIS = 30_000L;
  private static final long BROADCAST_SECONDS = 5L;

  private final ProxySyncProtocol.Aggregator aggregator = new ProxySyncProtocol.Aggregator();

  @Override
  public void onEnable() {
    var messenger = getProxy().getMessenger();
    messenger.registerChannel(ProxySyncProtocol.CHANNEL, this);
    messenger.registerOutgoingPluginChannel(this, ProxySyncProtocol.CHANNEL);
    getProxy().getPluginManager().registerListener(this, new Events());
    getProxy()
        .getScheduler()
        .schedule(
            this, this::broadcastAndPrune, BROADCAST_SECONDS, BROADCAST_SECONDS, TimeUnit.SECONDS);
    getLogger().info("Proxy sync enabled on channel " + ProxySyncProtocol.CHANNEL);
  }

  @Override
  public void onDisable() {
    var messenger = getProxy().getMessenger();
    messenger.unregisterChannel(ProxySyncProtocol.CHANNEL);
    messenger.unregisterOutgoingPluginChannel(this, ProxySyncProtocol.CHANNEL);
    aggregator.clear();
  }

  private void broadcastAndPrune() {
    if (aggregator.prune(System.currentTimeMillis(), STALE_MILLIS) > 0) {
      broadcast();
    }
  }

  private void broadcast() {
    var payload = ProxySyncProtocol.encode(aggregator.totals());
    for (var target : getProxy().getServers().values()) {
      target.sendData(ProxySyncProtocol.CHANNEL, payload);
    }
  }

  private final class Events implements Listener {

    @EventHandler
    public void onPluginMessage(PluginMessageEvent event) {
      if (!ProxySyncProtocol.CHANNEL.equals(event.getTag())
          || !(event.getSender() instanceof Server server)) {
        return;
      }
      event.setCancelled(true);
      var report = ProxySyncProtocol.decodeReport(event.getData());
      if (report == null) {
        return;
      }
      var name = server.getInfo() == null ? report.server() : server.getInfo().getName();
      aggregator.update(
          new ProxySyncProtocol.Report(name, report.fakePlayers(), report.realPlayers()),
          System.currentTimeMillis());
      broadcast();
    }

    @EventHandler
    public void onProxyPing(ProxyPingEvent event) {
      var ping = event.getResponse();
      var players = ping.getPlayers();
      if (players == null) {
        return;
      }
      var totals = aggregator.totals();
      if (totals.onlinePlayers() == 0) {
        return;
      }
      ping.setPlayers(
          new ServerPing.Players(
              Math.max(players.getMax(), totals.onlinePlayers()),
              totals.onlinePlayers(),
              players.getSample()));
      event.setResponse(ping);
    }
  }
}
