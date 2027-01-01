package io.github.endlesspixel.fakeplayer.proxy;

import io.github.endlesspixel.fakeplayer.proxy.batch.ProxyBatchConfig;
import io.github.endlesspixel.fakeplayer.proxy.batch.ProxyBatchMessages;
import io.github.endlesspixel.fakeplayer.proxy.batch.ProxyBatchProcessor;
import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import net.md_5.bungee.api.CommandSender;
import net.md_5.bungee.api.ServerPing;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.event.ProxyPingEvent;
import net.md_5.bungee.api.plugin.Command;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.api.plugin.Plugin;
import net.md_5.bungee.api.plugin.TabExecutor;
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
  private ProxyBatchProcessor batchProcessor;

  @Override
  public void onEnable() {
    getProxy().registerChannel(ProxySyncProtocol.CHANNEL);
    var config = ProxyBatchConfig.loadOrCreate(getDataFolder().toPath(), getLogger());
    this.batchProcessor =
        new ProxyBatchProcessor(
            aggregator,
            config.secret(),
            (server, payload) -> {
              var target = getProxy().getServerInfo(server);
              if (target != null) {
                target.sendData(ProxySyncProtocol.CHANNEL, payload);
              }
            });
    getProxy().getPluginManager().registerCommand(this, new BatchCommand());
    getProxy().getPluginManager().registerListener(this, new Events());
    getProxy()
        .getScheduler()
        .schedule(
            this, this::broadcastAndPrune, BROADCAST_SECONDS, BROADCAST_SECONDS, TimeUnit.SECONDS);
    getLogger().info("Proxy sync enabled on channel " + ProxySyncProtocol.CHANNEL);
  }

  @Override
  public void onDisable() {
    getProxy().unregisterChannel(ProxySyncProtocol.CHANNEL);
    getProxy().getPluginManager().unregisterCommands(this);
    getProxy().getPluginManager().unregisterListeners(this);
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
      var data = event.getData();
      var report = ProxySyncProtocol.decodeReport(data);
      var name =
          server.getInfo() == null
              ? report == null ? "" : report.server()
              : server.getInfo().getName();
      if (report != null) {
        aggregator.update(
            new ProxySyncProtocol.Report(name, report.fakePlayers(), report.realPlayers()),
            System.currentTimeMillis());
        broadcast();
        return;
      }
      var processor = batchProcessor;
      if (processor == null) {
        return;
      }
      if (!processor.handleRoster(name, data)) {
        processor.handleResult(name, data);
      }
    }

    @EventHandler
    public void onProxyPing(ProxyPingEvent event) {
      var ping = event.getResponse();
      var players = ping.getPlayers();
      if (players == null) {
        return;
      }
      var totals = aggregator.totals();
      if (aggregator.isEmpty()) {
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

  private final class BatchCommand extends Command implements TabExecutor {

    private BatchCommand() {
      super("fpbatch", "fakeplayer.proxy.batch", "proxyfp");
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
      var processor = batchProcessor;
      if (processor == null) {
        return;
      }
      var locale = sender instanceof ProxiedPlayer player ? player.getLocale() : Locale.ENGLISH;
      var requestId =
          processor.handleCommand(
              args,
              sender::sendMessage,
              ProxyBatchMessages.forLocale(locale),
              getProxy().getServers().keySet());
      if (requestId != null) {
        getProxy()
            .getScheduler()
            .schedule(
                BungeeProxyPlugin.this,
                () -> processor.expire(requestId),
                ProxyBatchProcessor.RESULT_TIMEOUT_SECONDS,
                TimeUnit.SECONDS);
      }
    }

    @Override
    public Iterable<String> onTabComplete(CommandSender sender, String[] args) {
      var processor = batchProcessor;
      if (processor == null) {
        return List.of();
      }
      return processor.suggest(args, getProxy().getServers().keySet());
    }
  }
}
