package io.github.hello09x.fakeplayer.v1_21_9.spi;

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
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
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
    var saved = server.getPlayerList().playerIo.load(handle.nameAndId()).orElse(null);
    var tag = (CompoundTag) NbtApply.merge(saved, snbt);
    var folia = FoliaPlayerPlacement.isFolia();
    Object spawnData = null;
    if (tag != null) {
      var input = TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag);
      handle.load(input);
      if (folia) {
        var mainWorld = WorldUtils.getMainWorld();
        var most = input.getLong("WorldUUIDMost");
        var least = input.getLong("WorldUUIDLeast");
        var worldId =
            most.isPresent() && least.isPresent() ? new UUID(most.get(), least.get()) : null;
        var world =
            NbtApply.savedWorld(
                worldId,
                input.getString("world").orElse(""),
                input.getString("Dimension").orElse(""),
                mainWorld);
        spawnData = input;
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
    // 假人不会发 ServerboundPlayerLoadedPacket, 显式标记已加载, 否则 ServerPlayer#isInvulnerableTo
    // 会一直把它当成无敌的, 无法被攻击
    handle.setClientLoaded(true);
    return new NMSServerPlayerImpl(handle.getBukkitEntity(), spawnData);
  }
}
