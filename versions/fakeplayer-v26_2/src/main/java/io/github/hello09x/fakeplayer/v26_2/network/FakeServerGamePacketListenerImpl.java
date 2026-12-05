package io.github.hello09x.fakeplayer.v26_2.network;

import io.github.endlesspixel.fakeplayer.core.util.PacketSendGuard;
import io.github.hello09x.fakeplayer.api.spi.NMSServerGamePacketListener;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import java.util.EnumSet;
import java.util.List;
import java.util.logging.Logger;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.bukkit.Bukkit;
import org.bukkit.plugin.messaging.StandardMessenger;
import org.jetbrains.annotations.NotNull;

public class FakeServerGamePacketListenerImpl extends ServerGamePacketListenerImpl
    implements NMSServerGamePacketListener {

  private final FakeplayerManager manager = Main.getInjector().getInstance(FakeplayerManager.class);
  private static final Logger log = Main.getInstance().getLogger();

  public FakeServerGamePacketListenerImpl(
      @NotNull MinecraftServer server,
      @NotNull Connection connection,
      @NotNull ServerPlayer player,
      @NotNull CommonListenerCookie cookie) {
    super(server, connection, player, cookie);
    Bukkit.getMessenger()
        .registerOutgoingPluginChannel(
            Main.getInstance(), StandardMessenger.validateAndCorrectChannel(BUNGEE_CORD_CHANNEL));
  }

  /**
   * 假人没有客户端, 永远不会发 ServerboundPlayerLoadedPacket, 而原版把「客户端未加载」的玩家 视为无敌 —— 结果就是无法攻击假人。这里直接报告已加载。
   *
   * <p>Fake players have no client and never send ServerboundPlayerLoadedPacket; the vanilla server
   * treats players with an "unloaded client" as invincible, making fake players unattackable.
   * Always report the client as loaded here.
   */
  @Override
  public boolean hasClientLoaded() {
    return true;
  }

  @Override
  public void send(Packet<?> packet) {
    try {
      this.dispatchPacket(packet);
    } catch (VirtualMachineError | ThreadDeath fatal) {
      throw fatal;
    } catch (Throwable e) {
      // 假人发不出包不能抛给调用方: 别的插件在自己的任务里往假人发消息, 异常会让它们的操作回滚
      // The fake player's packet sending must not throw to the caller: other plugins may send
      // messages to fake players inside their own tasks, and a thrown exception would roll back
      // those operations.
      PacketSendGuard.onFailure(e);
    }
  }

  private void dispatchPacket(Packet<?> packet) {
    if (packet instanceof ClientboundCustomPayloadPacket p) {
      this.handleCustomPayloadPacket(p);
    } else if (packet instanceof ClientboundSetEntityMotionPacket p) {
      this.handleClientboundSetEntityMotionPacket(p);
    } else if (packet instanceof ClientboundRespawnPacket) {
      this.player.hasChangedDimension();
    }
  }

  /**
   * 待应用的击退速度: 发包后服务端会立刻还原 deltaMovement, 只能在假人下一次 tick 之前应用
   *
   * <p>Pending knockback velocity: the server resets {@code deltaMovement} right after the packet
   * is sent, so it can only be applied before the fake player's next tick.
   */
  private volatile ClientboundSetEntityMotionPacket pendingMotion;

  public void handleClientboundSetEntityMotionPacket(
      @NotNull ClientboundSetEntityMotionPacket packet) {
    if (packet.id() == this.player.getId() && this.player.hurtMarked) {
      this.pendingMotion = packet;
    }
  }

  @Override
  public void applyPendingMotion() {
    var motion = this.pendingMotion;
    if (motion == null) {
      return;
    }
    this.pendingMotion = null;
    this.player.hurtMarked = true;
    this.player.lerpMotion(motion.movement());
  }

  private void handleCustomPayloadPacket(@NotNull ClientboundCustomPayloadPacket packet) {
    var payload = packet.payload();
    var resourceLocation = payload.type().id();
    var channel = resourceLocation.getNamespace() + ":" + resourceLocation.getPath();

    if (!channel.equals(BUNGEE_CORD_CORRECTED_CHANNEL)) {
      return;
    }

    if (!(payload instanceof DiscardedPayload p)) {
      return;
    }

    var recipient =
        Bukkit.getOnlinePlayers().stream().filter(manager::isNotFake).findAny().orElse(null);

    if (recipient == null) {
      log.warning("Failed to forward a plugin message cause non real players in the server");
      return;
    }

    var data = p.data();
    recipient.sendPluginMessage(Main.getInstance(), BUNGEE_CORD_CHANNEL, data);
  }

  /**
   * 自定义延迟 (ping), 负数表示使用服务端计算出的真实值
   *
   * <p>Custom latency (ping); a negative value falls back to the real value computed by the server.
   */
  private int fakePing = -1;

  @Override
  public int latency() {
    return this.fakePing >= 0 ? this.fakePing : super.latency();
  }

  @Override
  public void setPing(int ping, boolean broadcast) {
    this.fakePing = ping;
    if (broadcast) {
      // 原版每 30 秒才广播一次延迟, 这里主动广播让 Tab 列表立刻刷新
      // Vanilla only broadcasts latency once every 30 seconds; broadcast eagerly here so the
      // Tab list refreshes immediately.
      this.server
          .getPlayerList()
          .broadcastAll(
              new ClientboundPlayerInfoUpdatePacket(
                  EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY),
                  List.of(this.player)));
    }
  }
}
