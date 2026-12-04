package io.github.hello09x.fakeplayer.core.compat.profile;

import java.util.concurrent.CompletableFuture;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.profile.PlayerTextures;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 皮肤/档案兼容层。
 *
 * <p>Paper 的 {@code com.destroystokyo.paper.profile.PlayerProfile} 提供 {@code hasTextures()}/{@code
 * complete()}/{@code setProperty()} 等便捷方法, 而 Spigot 只有 {@code org.bukkit.profile.PlayerProfile} 的
 * {@code getTextures()}/{@code update()}。本接口把差异收敛到两个实现里, 上层 {@code FakeplayerSkinManager} 不再引用任何
 * Paper 专属类。
 */
public interface SkinCompat {

  /**
   * @return 玩家档案是否已有皮肤纹理
   */
  boolean hasTextures(@NotNull OfflinePlayer player);

  /** 异步补全玩家档案 (从 Mojang 拉取), 返回是否拿到纹理。 */
  @NotNull
  CompletableFuture<Boolean> completeAsync(@NotNull OfflinePlayer player);

  /** 取玩家档案中已有的纹理, 包含异步补全后缓存在兼容层里的那份。 */
  @Nullable
  PlayerTextures getTextures(@NotNull OfflinePlayer player);

  /** 把来源玩家的皮肤应用到假人。 */
  boolean apply(@NotNull Player to, @NotNull OfflinePlayer from);

  /**
   * 按名字查找已缓存的离线玩家, 不写入 usercache。
   *
   * <p>Paper 有 {@code getOfflinePlayerIfCached}, Spigot 只能遍历已缓存档案。
   */
  @Nullable
  OfflinePlayer findCached(@NotNull String name);
}
