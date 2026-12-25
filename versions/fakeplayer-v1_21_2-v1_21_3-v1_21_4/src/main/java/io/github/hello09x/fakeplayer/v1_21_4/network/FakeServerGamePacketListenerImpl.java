package io.github.hello09x.fakeplayer.v1_21_4.network;

import io.github.endlesspixel.fakeplayer.core.util.PacketSendGuard;
import io.github.hello09x.fakeplayer.api.spi.NMSServerGamePacketListener;
import io.github.hello09x.fakeplayer.api.util.Reflections;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.netty.buffer.ByteBuf;
import java.util.EnumSet;
import java.util.List;
import java.util.logging.Logger;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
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

  @Override
  public void send(Packet<?> packet) {
    try {
      this.dispatchPacket(packet);
    } catch (VirtualMachineError | ThreadDeath fatal) {
      throw fatal;
    } catch (Throwable e) {
      // 假人发不出包不能抛给调用方: 别的插件在自己的任务里往假人发消息, 异常会让它们的操作回滚
      PacketSendGuard.onFailure(e);
    }
  }

  private void dispatchPacket(Packet<?> packet) {
    if (packet instanceof ClientboundCustomPayloadPacket p) {
      this.handleCustomPayloadPacket(p);
    } else if (packet instanceof ClientboundSetEntityMotionPacket p) {
      this.handleClientboundSetEntityMotionPacket(p);
    }
  }

  /** 待应用的击退速度: 发包后服务端会立刻还原 deltaMovement, 只能在假人下一次 tick 之前应用 */
  private volatile ClientboundSetEntityMotionPacket pendingMotion;

  public void handleClientboundSetEntityMotionPacket(
      @NotNull ClientboundSetEntityMotionPacket packet) {
    if (packet.getId() == this.player.getId() && this.player.hurtMarked) {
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
    this.player.lerpMotion(motion.getXa(), motion.getYa(), motion.getZa());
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

    // 1.21.2/1.21.3 的 DiscardedPayload#data() 返回 FriendlyByteBuf, 1.21.4 改为 byte[]
    var data = Reflections.invokePublicMethod(p, "data");
    final byte[] message;
    if (data instanceof byte[] bytes) {
      message = bytes;
    } else if (data instanceof ByteBuf buffer) {
      message = new byte[buffer.readableBytes()];
      buffer.getBytes(buffer.readerIndex(), message);
    } else {
      log.warning(
          "Unsupported custom payload data type: "
              + (data == null ? "null" : data.getClass().getName()));
      return;
    }
    recipient.sendPluginMessage(Main.getInstance(), BUNGEE_CORD_CHANNEL, message);
  }

  /** 自定义延迟 (ping), 负数表示使用服务端计算出的真实值 */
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
      this.server
          .getPlayerList()
          .broadcastAll(
              new ClientboundPlayerInfoUpdatePacket(
                  EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY),
                  List.of(this.player)));
    }
  }
}
