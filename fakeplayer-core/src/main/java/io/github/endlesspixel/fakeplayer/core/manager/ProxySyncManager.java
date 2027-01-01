package io.github.endlesspixel.fakeplayer.core.manager;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.ArrayList;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 后端子服的代理同步管理器。
 *
 * <p>默认关闭。启用后周期性上报本服假人/真人数量到代理, 并接收代理广播的全网总数供占位符与 HTTP 接口读取。 未安装代理端或未启用时, 所有统计保持原来的单服口径。
 */
@Singleton
public class ProxySyncManager implements PluginMessageListener {

  private final FakeplayerConfig config;
  private final FakeplayerManager manager;

  private volatile ProxySyncProtocol.Totals totals;
  private TaskHandle task;
  private boolean registered;

  @Inject
  public ProxySyncManager(FakeplayerConfig config, FakeplayerManager manager) {
    this.config = config;
    this.manager = manager;
  }

  public synchronized void start() {
    if (!config.isProxySyncEnabled()) {
      return;
    }
    var main = Main.getInstance();
    var messenger = main.getServer().getMessenger();
    if (!registered) {
      messenger.registerIncomingPluginChannel(main, ProxySyncProtocol.CHANNEL, this);
      messenger.registerOutgoingPluginChannel(main, ProxySyncProtocol.CHANNEL);
      registered = true;
    }
    var periodTicks = Math.max(1L, config.getProxySyncInterval()) * 20L;
    task = Schedulers.globalTimer(main, 20L, periodTicks, this::report);
    if (config.isProxySyncBatchCommands()
        && (config.getProxySyncSecret() == null || config.getProxySyncSecret().isBlank())) {
      main.getLogger()
          .warning(
              "proxy-sync.batch-commands is enabled but proxy-sync.secret is empty; "
                  + "remote batch commands will be rejected");
    }
    main.getLogger().info("Proxy sync enabled on channel " + ProxySyncProtocol.CHANNEL);
  }

  public synchronized void stop() {
    if (task != null) {
      task.cancel();
      task = null;
    }
    if (registered) {
      var main = Main.getInstance();
      var messenger = main.getServer().getMessenger();
      messenger.unregisterIncomingPluginChannel(main, ProxySyncProtocol.CHANNEL, this);
      messenger.unregisterOutgoingPluginChannel(main, ProxySyncProtocol.CHANNEL);
      registered = false;
    }
    totals = null;
  }

  public void reload() {
    stop();
    start();
  }

  /** 代理广播的全网总数; 未启用或尚未收到广播时为 {@code null} */
  public @Nullable ProxySyncProtocol.Totals getTotals() {
    return totals;
  }

  @Override
  public void onPluginMessageReceived(
      @NotNull String channel, @NotNull Player player, byte[] message) {
    if (!ProxySyncProtocol.CHANNEL.equals(channel)) {
      return;
    }
    var received = ProxySyncProtocol.decodeTotals(message);
    if (received != null) {
      totals = received;
      return;
    }
    var secret = config.getProxySyncSecret();
    if (secret == null || secret.isBlank()) {
      return;
    }
    var request = ProxySyncProtocol.decodeExec(message, secret);
    if (request != null) {
      handleExec(request, secret);
    }
  }

  private void handleExec(ProxySyncProtocol.ExecRequest request, String secret) {
    var main = Main.getInstance();
    if (!config.isProxySyncBatchCommands()) {
      reply(request.requestId(), ProxySyncProtocol.ResultStatus.DISABLED, secret);
      return;
    }
    if (!main.isEnabled()) {
      reply(request.requestId(), ProxySyncProtocol.ResultStatus.ERROR, secret);
      return;
    }
    Schedulers.global(
        main,
        () -> {
          var status = ProxySyncProtocol.ResultStatus.ERROR;
          try {
            var ok =
                Bukkit.getServer()
                    .dispatchCommand(
                        Bukkit.getServer().getConsoleSender(), "fp " + request.command());
            status = ok ? ProxySyncProtocol.ResultStatus.OK : ProxySyncProtocol.ResultStatus.FAILED;
          } catch (Exception e) {
            main.getLogger().log(Level.WARNING, "Failed to execute proxy batch command", e);
          }
          reply(request.requestId(), status, secret);
        });
  }

  private void reply(String requestId, ProxySyncProtocol.ResultStatus status, String secret) {
    var main = Main.getInstance();
    var payload =
        ProxySyncProtocol.encodeResult(new ProxySyncProtocol.Result(requestId, status), secret);
    if (payload == null) {
      return;
    }
    Player relay = null;
    var online = Bukkit.getOnlinePlayers();
    for (var player : online) {
      if (this.manager.isNotFake(player)) {
        relay = player;
        break;
      }
    }
    if (relay == null && !online.isEmpty()) {
      relay = online.iterator().next();
    }
    if (relay == null) {
      return;
    }
    try {
      relay.sendPluginMessage(main, ProxySyncProtocol.CHANNEL, payload);
    } catch (RuntimeException e) {
      main.getLogger().log(Level.FINE, "Failed to send proxy batch result", e);
    }
  }

  private void report() {
    var main = Main.getInstance();
    try {
      var fakes = this.manager.getSize() + main.getPacketFakeplayerManager().getAll().size();
      // packet-only 假人不在 Bukkit 在线玩家列表里, 不能从在线人数里扣除;
      // 真实玩家数按实体假人过滤结果统计, 同时顺便选出用于转发插件消息的真人 relay。
      Player relay = null;
      var reals = 0;
      for (var player : Bukkit.getOnlinePlayers()) {
        if (this.manager.isNotFake(player)) {
          reals++;
          if (relay == null) {
            relay = player;
          }
        }
      }
      var server = serverName();
      var payload = ProxySyncProtocol.encode(new ProxySyncProtocol.Report(server, fakes, reals));
      var names = new ArrayList<String>();
      for (var fake : this.manager.getAll()) {
        if (fake != null) {
          names.add(fake.getName());
        }
      }
      for (var fake : main.getPacketFakeplayerManager().getAll()) {
        if (fake != null) {
          names.add(fake.name());
        }
      }
      names.sort(String.CASE_INSENSITIVE_ORDER);
      var rosterPayload =
          ProxySyncProtocol.encodeRoster(new ProxySyncProtocol.Roster(server, names));
      // BungeeCord / Velocity 都接受经由在线玩家转发的插件消息; 无真人在线时跳过, 下个周期再试
      if (relay != null) {
        relay.sendPluginMessage(main, ProxySyncProtocol.CHANNEL, payload);
        if (rosterPayload != null) {
          relay.sendPluginMessage(main, ProxySyncProtocol.CHANNEL, rosterPayload);
        }
      }
    } catch (Exception e) {
      main.getLogger().log(Level.FINE, "Failed to report fake player counts to proxy", e);
    }
  }

  private static @NotNull String serverName() {
    var name = Bukkit.getServer().getName();
    return name == null || name.isBlank() ? "backend" : name;
  }
}
