/*
 * Modified by yigemingzii, August 2026
 * - Exposed the fake channel for PacketEvents compatibility
 */
package io.github.hello09x.fakeplayer.v26_3.spi;

import io.github.hello09x.fakeplayer.api.spi.NMSNetwork;
import io.github.hello09x.fakeplayer.api.spi.NMSServerGamePacketListener;
import io.github.hello09x.fakeplayer.api.util.Reflections;
import io.github.hello09x.fakeplayer.v26_3.network.FakeConnection;
import io.github.hello09x.fakeplayer.v26_3.network.FakeServerGamePacketListenerImpl;
import java.net.InetAddress;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public class NMSNetworkImpl implements NMSNetwork {

  @NotNull private final FakeConnection connection;

  private NMSServerGamePacketListener serverGamePacketListener;

  public NMSNetworkImpl(@NotNull InetAddress address) {
    this.connection = new FakeConnection(address);
  }

  @Override
  public @NotNull Object getChannel() {
    return this.connection.getChannel();
  }

  @NotNull
  @Override
  public NMSServerGamePacketListener placeNewPlayer(
      @NotNull Server server, @NotNull Player player) {
    var handle = (ServerPlayer) Reflections.getHandle(player);
    // 用稳定的 Bukkit API 读取 uuid/name: getPlayerProfile() 在 Paper 与 Spigot 上的方法描述符不同
    // (返回 com.destroystokyo.paper.profile.PlayerProfile / org.bukkit.profile.PlayerProfile),
    // 编译期绑定 Paper 描述符会在 Spigot 上抛 NoSuchMethodError。
    var gameProfile = new com.mojang.authlib.GameProfile(player.getUniqueId(), player.getName());
    var cookie = CommonListenerCookie.createInitial(gameProfile, false);
    var mcServer = (MinecraftServer) Reflections.getServer(server);
    mcServer.getPlayerList().placeNewPlayer(this.connection, handle, cookie);

    var listener = new FakeServerGamePacketListenerImpl(mcServer, this.connection, handle, cookie);
    this.serverGamePacketListener = listener;
    handle.connection = listener;
    return listener;
  }

  @NotNull
  @Override
  public NMSServerGamePacketListener getServerGamePacketListener() throws IllegalStateException {
    if (this.serverGamePacketListener == null) {
      throw new IllegalStateException("not initialized");
    }
    return this.serverGamePacketListener;
  }
}
