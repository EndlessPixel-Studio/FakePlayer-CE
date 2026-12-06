package io.github.hello09x.fakeplayer.v1_21_5.spi;

import com.mojang.authlib.GameProfile;
import io.github.hello09x.devtools.core.utils.WorldUtils;
import io.github.hello09x.fakeplayer.api.spi.NMSServer;
import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import io.github.hello09x.fakeplayer.api.util.NbtApply;
import io.github.hello09x.fakeplayer.api.util.Reflections;
import io.github.hello09x.fakeplayer.core.platform.FoliaPlayerPlacement;
import java.util.UUID;
import lombok.Getter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class NMSServerImpl implements NMSServer {

  @Getter private final MinecraftServer handle;

  public NMSServerImpl(@NotNull Server server) {
    this.handle = (MinecraftServer) Reflections.getServer(server);
  }

  @Override
  public @NotNull NMSServerPlayer newPlayer(@NotNull UUID uuid, @NotNull String name) {
    return this.newPlayer(uuid, name, null);
  }

  @Override
  public @NotNull NMSServerPlayer newPlayer(
      @NotNull UUID uuid, @NotNull String name, @Nullable String snbt) {
    var server = new NMSServerImpl(Bukkit.getServer()).getHandle();
    var handle =
        new ServerPlayer(
            new NMSServerImpl(Bukkit.getServer()).getHandle(),
            new NMSServerLevelImpl(WorldUtils.getMainWorld()).getHandle(),
            new GameProfile(uuid, name),
            ClientInformation.createDefault());
    var saved = server.getPlayerList().playerIo.load(handle).orElse(null);
    var tag = (CompoundTag) NbtApply.merge(saved, snbt);
    var folia = FoliaPlayerPlacement.isFolia();
    Object spawnData = null;
    if (tag != null) {
      handle.load(tag);
      if (folia) {
        var mainWorld = WorldUtils.getMainWorld();
        var most = tag.getLong("WorldUUIDMost");
        var least = tag.getLong("WorldUUIDLeast");
        var worldId =
            most.isPresent() && least.isPresent() ? new UUID(most.get(), least.get()) : null;
        var world =
            NbtApply.savedWorld(
                worldId,
                tag.getString("world").orElse(""),
                tag.getString("Dimension").orElse(""),
                mainWorld);
        spawnData = tag;
        handle.setServerLevel(
            new NMSServerLevelImpl(world == null ? mainWorld : world).getHandle());
        if (world == null) {
          var fallback = mainWorld.getSpawnLocation();
          new NMSServerPlayerImpl(handle.getBukkitEntity())
              .absMoveTo(
                  fallback.getX(),
                  fallback.getY(),
                  fallback.getZ(),
                  fallback.getYaw(),
                  fallback.getPitch());
        }
      }
    }
    return new NMSServerPlayerImpl(handle.getBukkitEntity(), spawnData);
  }
}
