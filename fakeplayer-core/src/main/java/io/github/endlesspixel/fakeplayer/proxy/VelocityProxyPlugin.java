package io.github.endlesspixel.fakeplayer.proxy;

import com.google.inject.Inject;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyPingEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ConsoleCommandSource;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.ServerPing;
import io.github.endlesspixel.fakeplayer.proxy.batch.ProxyBatchConfig;
import io.github.endlesspixel.fakeplayer.proxy.batch.ProxyBatchMessages;
import io.github.endlesspixel.fakeplayer.proxy.batch.ProxyBatchProcessor;
import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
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
  private final ProxyBatchProcessor batchProcessor;

  @Inject
  public VelocityProxyPlugin(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
    this.server = server;
    this.logger = logger;
    var config = ProxyBatchConfig.loadOrCreate(dataDirectory, logger);
    this.batchProcessor =
        new ProxyBatchProcessor(
            aggregator,
            config.secret(),
            (name, payload) ->
                server
                    .getServer(name)
                    .ifPresent(target -> target.sendPluginMessage(channel, payload)));

    server.getChannelRegistrar().register(channel);
    server.getEventManager().register(this, new Events());
    registerBatchCommand();
    server
        .getScheduler()
        .buildTask(this, this::broadcastAndPrune)
        .repeat(Duration.ofSeconds(BROADCAST_SECONDS))
        .schedule();
    logger.info("Proxy sync enabled on channel " + ProxySyncProtocol.CHANNEL);
  }

  private List<String> serverNames() {
    return server.getAllServers().stream().map(target -> target.getServerInfo().getName()).toList();
  }

  private void registerBatchCommand() {
    var commandManager = server.getCommandManager();
    commandManager.register(
        commandManager.metaBuilder("fpbatch").aliases("proxyfp").plugin(this).build(),
        new SimpleCommand() {
          @Override
          public void execute(Invocation invocation) {
            var source = invocation.source();
            var locale = localeOf(source);
            var requestId =
                batchProcessor.handleCommand(
                    invocation.arguments(),
                    source::sendPlainMessage,
                    ProxyBatchMessages.forLocale(locale),
                    serverNames());
            if (requestId != null) {
              server
                  .getScheduler()
                  .buildTask(VelocityProxyPlugin.this, () -> batchProcessor.expire(requestId))
                  .delay(ProxyBatchProcessor.RESULT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                  .schedule();
            }
          }

          @Override
          public boolean hasPermission(Invocation invocation) {
            var source = invocation.source();
            return source instanceof ConsoleCommandSource
                || source.hasPermission("fakeplayer.proxy.batch");
          }

          @Override
          public List<String> suggest(Invocation invocation) {
            return batchProcessor.suggest(invocation.arguments(), serverNames());
          }
        });
  }

  private static Locale localeOf(com.velocitypowered.api.command.CommandSource source) {
    // Avoid referencing Player directly: Velocity 4.x API classes pull Adventure 5 types that are
    // intentionally excluded from the compile classpath, while player implementations expose the
    // locale through this method at runtime.
    try {
      var method = source.getClass().getMethod("getEffectiveLocale");
      var value = method.invoke(source);
      return value instanceof Locale locale ? locale : Locale.ENGLISH;
    } catch (ReflectiveOperationException | RuntimeException e) {
      return Locale.ENGLISH;
    }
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
      var data = event.getData();
      var report = ProxySyncProtocol.decodeReport(data);
      var serverName =
          connection.getServerInfo() == null
              ? report == null ? "" : report.server()
              : connection.getServerInfo().getName();
      if (report != null) {
        aggregator.update(
            new ProxySyncProtocol.Report(serverName, report.fakePlayers(), report.realPlayers()),
            System.currentTimeMillis());
        broadcast();
        return;
      }
      if (!batchProcessor.handleRoster(serverName, data)) {
        batchProcessor.handleResult(serverName, data);
      }
    }

    @Subscribe
    public void onProxyPing(ProxyPingEvent event) {
      var ping = event.getPing();
      var totals = aggregator.totals();
      if (aggregator.isEmpty()) {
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
