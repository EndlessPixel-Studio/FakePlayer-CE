package io.github.hello09x.fakeplayer.v1_21_6.spi;

import io.github.hello09x.fakeplayer.api.spi.NMSNetwork;
import io.github.hello09x.fakeplayer.api.spi.NMSServerGamePacketListener;
import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import io.github.hello09x.fakeplayer.api.util.Reflections;
import io.github.hello09x.fakeplayer.core.platform.FoliaPlayerPlacement;
import io.github.hello09x.fakeplayer.v1_21_6.network.FakeConnection;
import io.github.hello09x.fakeplayer.v1_21_6.network.FakeServerGamePacketListenerImpl;
import java.net.InetAddress;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class NMSNetworkImpl implements NMSNetwork {

  @NotNull private final FakeConnection connection;

  private NMSServerGamePacketListener serverGamePacketListener;

  public NMSNetworkImpl(@NotNull InetAddress address) {
    this.connection = new FakeConnection(address);
  }

  @NotNull
  @Override
  public NMSServerGamePacketListener placeNewPlayer(
      @NotNull Server server, @NotNull Player player) {
    return this.place(server, player, null);
  }

  @Override
  public @NotNull NMSServerGamePacketListener placeNewPlayer(
      @NotNull Server server, @NotNull Player player, @NotNull NMSServerPlayer preparedPlayer) {
    return this.place(server, player, preparedPlayer.takeSpawnData());
  }

  private NMSServerGamePacketListener place(
      Server server, Player player, @Nullable Object spawnData) {
    var handle = (ServerPlayer) Reflections.getHandle(player);
    // 用稳定的 Bukkit API 读取 uuid/name: getPlayerProfile() 在 Paper 与 Spigot 上的方法描述符不同
    // (返回 com.destroystokyo.paper.profile.PlayerProfile / org.bukkit.profile.PlayerProfile),
    // 编译期绑定 Paper 描述符会在 Spigot 上抛 NoSuchMethodError。
    var gameProfile = new com.mojang.authlib.GameProfile(player.getUniqueId(), player.getName());
    var cookie = CommonListenerCookie.createInitial(gameProfile, false);
    var mcServer = (MinecraftServer) Reflections.getServer(server);
    if (!FoliaPlayerPlacement.place(
        mcServer.getPlayerList(),
        this.connection,
        handle,
        cookie,
        spawnData,
        () ->
            new ProblemReporter.ScopedCollector(
                handle.problemPath(), com.mojang.logging.LogUtils.getLogger()),
        player.getName(),
        player.getLocation())) {
      mcServer.getPlayerList().placeNewPlayer(this.connection, handle, cookie);
    }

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
