package io.github.hello09x.fakeplayer.v26_3.spi;

import com.mojang.authlib.GameProfile;
import io.github.hello09x.devtools.core.utils.WorldUtils;
import io.github.hello09x.fakeplayer.api.spi.NMSServer;
import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import io.github.hello09x.fakeplayer.api.util.NbtApply;
import io.github.hello09x.fakeplayer.api.util.Reflections;
import java.util.UUID;
import lombok.Getter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class NMSServerImpl implements NMSServer {

  @Getter private final MinecraftServer handle;

  public NMSServerImpl(@NotNull Server server) {
    this.handle = (MinecraftServer) Reflections.getMinecraftServer(server, MinecraftServer.class);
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
    var tag = NbtApply.merge(saved, snbt);
    if (tag != null) {
      var input =
          TagValueInput.create(
              ProblemReporter.DISCARDING, server.registryAccess(), (CompoundTag) tag);
      // Direct placement bypasses PrepareSpawnTask, which normally resolves the saved world
      // and applies the saved position after loading the rest of the player data.
      var position =
          new ServerPlayer.SavedPosition(
              input.read("Dimension", Level.RESOURCE_KEY_CODEC),
              input.read("Pos", Vec3.CODEC),
              input.read("Rotation", Vec2.CODEC));
      var most = input.getLong("WorldUUIDMost");
      var least = input.getLong("WorldUUIDLeast");
      var worldName = input.getString("world");
      var level = handle.level();
      boolean missingWorld = false;
      if (most.isPresent() && least.isPresent() || worldName.isPresent()) {
        var world =
            most.isPresent() && least.isPresent()
                ? Bukkit.getWorld(new UUID(most.get(), least.get()))
                : Bukkit.getWorld(worldName.orElseThrow());
        missingWorld = world == null;
        if (world != null) {
          level = new NMSServerLevelImpl(world).getHandle();
        }
      } else if (position.dimension().isPresent()) {
        var savedLevel = server.getLevel(position.dimension().get());
        missingWorld = savedLevel == null;
        if (savedLevel != null) {
          level = savedLevel;
        }
      }
      var fallback = level.getWorld().getSpawnLocation();
      handle.setServerLevel(level);
      handle.load(input);
      if (missingWorld || position.position().isEmpty()) {
        handle.snapTo(
            fallback.getX(),
            fallback.getY(),
            fallback.getZ(),
            fallback.getYaw(),
            fallback.getPitch());
      } else {
        var rotation = position.rotation().orElse(null);
        handle.snapTo(
            position.position().get(),
            rotation == null ? fallback.getYaw() : rotation.x,
            rotation == null ? fallback.getPitch() : rotation.y);
      }
    }
    return new NMSServerPlayerImpl(handle.getBukkitEntity());
  }
}
