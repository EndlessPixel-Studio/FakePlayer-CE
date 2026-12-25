package io.github.hello09x.fakeplayer.v1_20_1.spi;

import io.github.hello09x.fakeplayer.api.spi.NMSNetwork;
import io.github.hello09x.fakeplayer.api.spi.NMSServerGamePacketListener;
import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import io.github.hello09x.fakeplayer.api.util.Reflections;
import io.github.hello09x.fakeplayer.core.platform.FoliaPlayerPlacement;
import io.github.hello09x.fakeplayer.v1_20_1.network.FakeConnection;
import io.github.hello09x.fakeplayer.v1_20_1.network.FakeServerGamePacketListenerImpl;
import java.net.InetAddress;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class NMSNetworkImpl implements NMSNetwork {

  private final @NotNull FakeConnection connection;

  private NMSServerGamePacketListener serverGamePacketListener;

  public NMSNetworkImpl(@NotNull InetAddress address) {
    this.connection = new FakeConnection(address);
  }

  @Override
  public @NotNull NMSServerGamePacketListener placeNewPlayer(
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
    var mcServer = (MinecraftServer) Reflections.getServer(server);
    if (!FoliaPlayerPlacement.place(
        mcServer.getPlayerList(),
        this.connection,
        handle,
        null,
        spawnData,
        null,
        player.getName(),
        player.getLocation())) {
      mcServer.getPlayerList().placeNewPlayer(this.connection, handle);
    }
    var listener = new FakeServerGamePacketListenerImpl(mcServer, this.connection, handle);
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
