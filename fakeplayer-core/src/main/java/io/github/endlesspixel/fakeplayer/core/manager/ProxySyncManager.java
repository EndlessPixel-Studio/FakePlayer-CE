package io.github.endlesspixel.fakeplayer.core.manager;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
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
  public void onPluginMessage(@NotNull String channel, @Nullable Player player, byte[] message) {
    if (!ProxySyncProtocol.CHANNEL.equals(channel)) {
      return;
    }
    var received = ProxySyncProtocol.decodeTotals(message);
    if (received != null) {
      totals = received;
    }
  }

  private void report() {
    var main = Main.getInstance();
    try {
      var fakes = this.manager.getSize() + main.getPacketFakeplayerManager().getAll().size();
      var reals = Math.max(0, Bukkit.getOnlinePlayers().size() - fakes);
      var payload =
          ProxySyncProtocol.encode(new ProxySyncProtocol.Report(serverName(), fakes, reals));
      var messenger = main.getServer().getMessenger();
      // BungeeCord 只接受经由在线玩家转发的插件消息, Velocity 现代转发两种都支持
      var relay = findRelayPlayer();
      if (relay != null) {
        relay.sendPluginMessage(main, ProxySyncProtocol.CHANNEL, payload);
      } else {
        messenger.sendPluginMessage(main, ProxySyncProtocol.CHANNEL, payload);
      }
    } catch (Exception e) {
      main.getLogger().log(Level.FINE, "Failed to report fake player counts to proxy", e);
    }
  }

  private static @Nullable Player findRelayPlayer() {
    for (var player : Bukkit.getOnlinePlayers()) {
      if (this.manager.isNotFake(player)) {
        return player;
      }
    }
    return null;
  }

  private static @NotNull String serverName() {
    var name = Bukkit.getServer().getName();
    return name == null || name.isBlank() ? "backend" : name;
  }
}
