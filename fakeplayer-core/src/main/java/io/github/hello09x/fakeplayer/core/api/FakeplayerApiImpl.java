package io.github.hello09x.fakeplayer.core.api;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.api.FakeplayerApi;
import io.github.hello09x.fakeplayer.api.action.ActionRegistry;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.core.entity.Fakeplayer;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.packet.PacketFakeplayerManager;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.profile.PlayerTextures;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

/** {@link FakeplayerApi} 的实现, 委托给 {@link FakeplayerList}。 */
@Singleton
public final class FakeplayerApiImpl implements FakeplayerApi {

  private final FakeplayerList playerList;
  private final ActionManager actionManager;
  private final ActionRegistry actionRegistry;
  private final PacketFakeplayerManager packetManager;

  @Inject
  public FakeplayerApiImpl(
      FakeplayerList playerList,
      ActionManager actionManager,
      ActionRegistry actionRegistry,
      PacketFakeplayerManager packetManager) {
    this.playerList = playerList;
    this.actionManager = actionManager;
    this.actionRegistry = actionRegistry;
    this.packetManager = packetManager;
  }

  @Override
  public boolean isFake(@NotNull Player player) {
    return playerList.getByUUID(player.getUniqueId()) != null;
  }

  @Override
  public boolean isFake(@NotNull UUID uuid) {
    return playerList.getByUUID(uuid) != null || packetManager.isFake(uuid);
  }

  @Override
  public @Nullable Player get(@NotNull String name) {
    return toPlayer(playerList.getByName(name));
  }

  @Override
  public @Nullable Player get(@NotNull UUID uuid) {
    return toPlayer(playerList.getByUUID(uuid));
  }

  @Override
  public @NotNull @Unmodifiable List<Player> getAll() {
    return playerList.getAll().stream().map(Fakeplayer::getPlayer).toList();
  }

  @Override
  public @NotNull CompletableFuture<PlayerTextures> getTextures(@NotNull String name) {
    var compat = Platforms.skinCompat();
    var offline = compat.findCached(name);
    if (offline == null) {
      return CompletableFuture.completedFuture(null);
    }

    return compat
        .completeAsync(offline)
        .thenApply(
            success -> {
              if (!success) {
                return null;
              }
              var textures = compat.getTextures(offline);
              return textures == null ? null : copy(textures);
            });
  }

  private static @NotNull PlayerTextures copy(@NotNull PlayerTextures source) {
    var copy = Bukkit.createPlayerProfile(UUID.randomUUID(), "texture-copy").getTextures();
    copy.clear();
    if (source.getSkin() != null) {
      copy.setSkin(source.getSkin(), source.getSkinModel());
    }
    if (source.getCape() != null) {
      copy.setCape(source.getCape());
    }
    return copy;
  }

  @Override
  public @Nullable String getCreatorName(@NotNull Player fake) {
    var fp = playerList.getByUUID(fake.getUniqueId());
    return fp == null ? null : fp.getCreator().getName();
  }

  @Override
  public @Nullable CommandSender getCreator(@NotNull Player fake) {
    var fp = playerList.getByUUID(fake.getUniqueId());
    return fp == null ? null : fp.getCreator();
  }

  @Override
  public @NotNull ActionRegistry getActionRegistry() {
    return this.actionRegistry;
  }

  @Override
  public void executeAction(
      @NotNull Player fake, @NotNull String actionName, @NotNull ActionSetting setting) {
    this.actionManager.executeOnce(fake, actionName, setting);
  }

  @Override
  public int size() {
    return playerList.getSize() + packetManager.getAll().size();
  }

  private static @Nullable Player toPlayer(@Nullable Fakeplayer fake) {
    return fake == null ? null : fake.getPlayer();
  }
}
