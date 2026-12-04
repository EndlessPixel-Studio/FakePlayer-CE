package io.github.hello09x.fakeplayer.core.compat.profile;

import com.destroystokyo.paper.profile.PlayerProfile;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.profile.PlayerTextures;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Paper 及其上游分支的皮肤实现: 直接使用 PaperAPI 的 PlayerProfile 便捷方法。 */
public final class PaperSkinCompat implements SkinCompat {

  private final com.google.common.cache.Cache<UUID, PlayerProfile> profileCache =
      com.google.common.cache.CacheBuilder.newBuilder()
          .expireAfterWrite(Duration.ofHours(1))
          .build();

  @Override
  public boolean hasTextures(@NotNull OfflinePlayer player) {
    var profile = player.getPlayerProfile();
    if (!profile.hasTextures()) {
      profile = this.profileCache.getIfPresent(player.getUniqueId());
    }
    return profile != null && profile.hasTextures();
  }

  @Override
  public @NotNull CompletableFuture<Boolean> completeAsync(@NotNull OfflinePlayer player) {
    var profile = player.getPlayerProfile();
    return CompletableFuture.supplyAsync(() -> profile.complete()) // Paper: 同步阻塞拉取 Mojang 档案
        .thenApply(
            success -> {
              if (success && profile.hasTextures()) {
                this.profileCache.put(player.getUniqueId(), profile);
              }
              return success && profile.hasTextures();
            });
  }

  @Override
  public @Nullable PlayerTextures getTextures(@NotNull OfflinePlayer player) {
    var profile = player.getPlayerProfile();
    if (profile.hasTextures()) {
      return profile.getTextures();
    }
    var cached = this.profileCache.getIfPresent(player.getUniqueId());
    return cached != null && cached.hasTextures() ? cached.getTextures() : null;
  }

  @Override
  public boolean apply(@NotNull Player to, @NotNull OfflinePlayer from) {
    var profile = from.getPlayerProfile();
    if (!profile.hasTextures()) {
      profile = this.profileCache.getIfPresent(from.getUniqueId());
    }
    if (profile == null || !profile.hasTextures()) {
      return false;
    }
    this.setTexture(to, profile);
    return true;
  }

  private void setTexture(@NotNull Player to, @NotNull PlayerProfile fromProfile) {
    var toProfile = to.getPlayerProfile();
    toProfile.setTextures(fromProfile.getTextures());
    fromProfile.getProperties().stream()
        .filter(p -> p.getName().equals("textures"))
        .findAny()
        .ifPresent(toProfile::setProperty);
    to.setPlayerProfile(toProfile);
  }

  @Override
  public @Nullable OfflinePlayer findCached(@NotNull String name) {
    // Paper 提供不写 usercache 的查询方法, 避免 #169 的占位记录污染。
    return Bukkit.getOfflinePlayerIfCached(name);
  }
}
