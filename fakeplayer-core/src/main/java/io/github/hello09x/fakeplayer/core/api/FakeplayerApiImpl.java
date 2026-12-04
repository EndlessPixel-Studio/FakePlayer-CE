package io.github.hello09x.fakeplayer.core.api;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.api.FakeplayerApi;
import io.github.hello09x.fakeplayer.core.entity.Fakeplayer;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import java.util.List;
import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

/** {@link FakeplayerApi} 的实现, 委托给 {@link FakeplayerList}。 */
@Singleton
public final class FakeplayerApiImpl implements FakeplayerApi {

  private final FakeplayerList playerList;

  @Inject
  public FakeplayerApiImpl(FakeplayerList playerList) {
    this.playerList = playerList;
  }

  @Override
  public boolean isFake(@NotNull Player player) {
    return playerList.getByUUID(player.getUniqueId()) != null;
  }

  @Override
  public boolean isFake(@NotNull UUID uuid) {
    return playerList.getByUUID(uuid) != null;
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
  public int size() {
    return playerList.getSize();
  }

  private static @Nullable Player toPlayer(@Nullable Fakeplayer fake) {
    return fake == null ? null : fake.getPlayer();
  }
}
