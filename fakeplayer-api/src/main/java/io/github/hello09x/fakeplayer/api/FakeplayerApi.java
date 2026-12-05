package io.github.hello09x.fakeplayer.api;

import io.github.hello09x.fakeplayer.api.action.ActionRegistry;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.profile.PlayerTextures;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

/**
 * FakePlayer-CE 提供给其他插件使用的只读查询接口。
 *
 * <p>实现由 FakePlayer-CE 在启用时注册, 其他插件请通过 {@link FakeplayerAPI} 获取, 不要自行实现本接口。
 *
 * <p>所有查询均针对当前在线的假人; 假人下线后会从查询范围中移除。
 */
public interface FakeplayerApi {

  /**
   * 判断一名玩家是否是假人。
   *
   * <p>这是 {@code #139} 的核心用途: 登录插件、白名单插件等可借此跳过对假人的校验。
   *
   * @param player 玩家
   * @return 该玩家当前是否是一个假人
   */
  boolean isFake(@NotNull Player player);

  /**
   * 按 UUID 判断一名玩家是否是假人。
   *
   * @param uuid 玩家 UUID
   * @return 该 UUID 当前是否属于一个假人
   */
  boolean isFake(@NotNull UUID uuid);

  /**
   * 按名称查找在线假人。
   *
   * @param name 假人名称 (大小写不敏感)
   * @return 对应的假人玩家, 不存在则返回 {@code null}
   */
  @Nullable
  Player get(@NotNull String name);

  /**
   * 按 UUID 查找在线假人。
   *
   * @param uuid 假人 UUID
   * @return 对应的假人玩家, 不存在则返回 {@code null}
   */
  @Nullable
  Player get(@NotNull UUID uuid);

  /**
   * 获取当前所有在线假人。
   *
   * @return 在线假人的不可变列表
   */
  @NotNull
  @Unmodifiable
  List<Player> getAll();

  /**
   * 按名字查询玩家皮肤纹理, 缓存未命中时异步从 Mojang 拉取。
   *
   * <p>返回的是脱离档案的副本, 修改它不会影响服务器或假人。名字必须是服务器已见过的玩家。
   *
   * @param name 玩家名
   * @return 纹理; 玩家不存在或没有纹理时返回 {@code null}
   */
  @NotNull
  CompletableFuture<PlayerTextures> getTextures(@NotNull String name);

  /**
   * 获取假人的创建者名称。
   *
   * @param fake 假人玩家
   * @return 创建者名称, 若该玩家不是假人或无法获取则返回 {@code null}
   */
  @Nullable
  String getCreatorName(@NotNull Player fake);

  /**
   * 获取假人的创建者。
   *
   * @param fake 假人玩家
   * @return 创建者, 若该玩家不是假人或无法获取则返回 {@code null}
   */
  @Nullable
  CommandSender getCreator(@NotNull Player fake);

  /**
   * 获取动作注册表，可注册自定义动作或查询内置动作。
   *
   * @return 动作注册表
   */
  @NotNull
  ActionRegistry getActionRegistry();

  /**
   * 让假人执行指定动作。名称不区分大小写，内置动作与第三方注册的动作都可用。
   *
   * <p>必须在假人所属的实体线程调用。
   *
   * @param fake 假人
   * @param actionName 动作名称
   * @param setting 动作参数（次数、间隔、消息等）
   * @throws IllegalArgumentException 动作不存在时抛出
   */
  void executeAction(
      @NotNull Player fake, @NotNull String actionName, @NotNull ActionSetting setting);

  /**
   * 获取当前在线假人的数量。
   *
   * @return 在线假人数量
   */
  int size();
}
