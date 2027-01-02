/*
 * Modified by yigemingzii, August 2026
 * - Cleaned up PacketEvents fake-channel registrations
 */
package io.github.hello09x.fakeplayer.core.manager;

import static net.kyori.adventure.text.Component.*;
import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.*;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.endlesspixel.fakeplayer.core.manager.AutoScheduleManager;
import io.github.endlesspixel.fakeplayer.core.manager.TpsAdaptiveLimitManager;
import io.github.endlesspixel.fakeplayer.core.util.PlayerDataMigration;
import io.github.hello09x.devtools.command.exception.CommandException;
import io.github.hello09x.devtools.core.utils.Exceptions;
import io.github.hello09x.devtools.core.utils.MetadataUtils;
import io.github.hello09x.fakeplayer.api.event.FakeplayerPreparingEvent;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.api.util.Reflections;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.compat.PacketEventsCompat;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.constant.MetadataKeys;
import io.github.hello09x.fakeplayer.core.economy.EconomyService;
import io.github.hello09x.fakeplayer.core.entity.Fakeplayer;
import io.github.hello09x.fakeplayer.core.entity.SpawnOption;
import io.github.hello09x.fakeplayer.core.manager.feature.FakeplayerFeatureManager;
import io.github.hello09x.fakeplayer.core.manager.naming.NameManager;
import io.github.hello09x.fakeplayer.core.manager.naming.SequenceName;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerSkinRepository;
import io.github.hello09x.fakeplayer.core.repository.model.Feature;
import io.github.hello09x.fakeplayer.core.util.AddressUtils;
import io.github.hello09x.fakeplayer.core.util.Commands;
import io.github.hello09x.fakeplayer.core.util.OfflineCreator;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.logging.Logger;
import lombok.AllArgsConstructor;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.metadata.MetadataValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Singleton
public class FakeplayerManager {

  public static final String REMOVAL_REASON_PREFIX = "[fakeplayer] ";

  private static final Logger log = Main.getInstance().getLogger();

  private final NameManager nameManager;
  private final FakeplayerList playerList;
  private final FakeplayerFeatureManager featureManager;
  private final AiChatManager aiChatManager;
  private final NMSBridge nms;
  private final FakeplayerConfig config;
  private final FakeplayerSkinRepository skinRepository;
  private final TpsAdaptiveLimitManager tpsLimiter;
  private final AutoScheduleManager autoScheduleManager;
  private final EconomyService economy;

  /** 名称解析 (JDBC / usercache 查询) 专用单线程, 顺延主线程并串行化名称分配 (#198) */
  private final ExecutorService nameResolver =
      Executors.newSingleThreadExecutor(
          runnable -> {
            var thread = new Thread(runnable, "FakePlayer-CE NameResolver");
            thread.setDaemon(true);
            return thread;
          });

  private volatile boolean stopping;

  private volatile @Nullable Method removeMethod;
  private volatile @Nullable Method broadcastMethod;
  private volatile boolean playerListMethodsResolved;

  @Inject
  public FakeplayerManager(
      NameManager nameManager,
      FakeplayerList playerList,
      FakeplayerFeatureManager featureManager,
      NMSBridge nms,
      FakeplayerConfig config,
      AiChatManager aiChatManager,
      FakeplayerSkinRepository skinRepository,
      TpsAdaptiveLimitManager tpsLimiter,
      EconomyService economy,
      AutoScheduleManager autoScheduleManager) {
    this.nameManager = nameManager;
    this.playerList = playerList;
    this.featureManager = featureManager;
    this.nms = nms;
    this.config = config;
    this.aiChatManager = aiChatManager;
    this.skinRepository = skinRepository;
    this.tpsLimiter = tpsLimiter;
    this.economy = economy;
    this.autoScheduleManager = autoScheduleManager;

    this.tpsLimiter.start();
    this.autoScheduleManager.start();
  }

  /**
   * 创建一个假人
   *
   * @param creator 创建者
   * @param spawnAt 生成地点
   */
  public @NotNull CompletableFuture<Player> spawnAsync(
      @NotNull CommandSender creator,
      @Nullable String name,
      @NotNull Location spawnAt,
      long lifespan) {
    return this.spawnAsync(creator, name, spawnAt, lifespan, null);
  }

  /**
   * 创建假人, 可指定 UUID
   *
   * @param uuid 指定的 UUID, 为空时按名称生成
   */
  public @NotNull CompletableFuture<Player> spawnAsync(
      @NotNull CommandSender creator,
      @Nullable String name,
      @NotNull Location spawnAt,
      long lifespan,
      @Nullable UUID uuid) {
    return this.spawnAsync(creator, name, spawnAt, lifespan, uuid, null);
  }

  public @NotNull CompletableFuture<Player> spawnAsync(
      @NotNull CommandSender creator,
      @Nullable String name,
      @NotNull Location spawnAt,
      long lifespan,
      @Nullable UUID uuid,
      @Nullable String snbt) {
    var destination = spawnAt.clone();
    var result = new CompletableFuture<Player>();
    if (this.stopping || this.nameResolver.isShutdown()) {
      result.completeExceptionally(new IllegalStateException("Plugin is disabled"));
      return result;
    }
    try {
      // 名称解析包含 JDBC 与 usercache 查询, 放到专用线程串行执行, 不阻塞主线程 (#198)
      CompletableFuture.supplyAsync(
              () -> this.resolveSequenceName(creator, name, uuid), nameResolver)
          .whenComplete(
              (sn, error) -> {
                if (error != null) {
                  result.completeExceptionally(unwrap(error));
                  return;
                }
                try {
                  Schedulers.global(
                      Main.getInstance(),
                      () -> this.continueSpawn(creator, sn, destination, lifespan, snbt, result));
                } catch (RuntimeException scheduleError) {
                  this.nameManager.unregister(sn);
                  result.completeExceptionally(scheduleError);
                }
              });
    } catch (java.util.concurrent.RejectedExecutionException e) {
      result.completeExceptionally(new IllegalStateException("Plugin is disabled", e));
    }
    return result;
  }

  /** 名称解析完成后回到全局线程真正生成假人, 并把结果接到调用方拿到的 future 上 */
  private void continueSpawn(
      @NotNull CommandSender creator,
      @NotNull SequenceName sn,
      @NotNull Location destination,
      long lifespan,
      @Nullable String snbt,
      @NotNull CompletableFuture<Player> result) {
    if (result.isCancelled()) {
      this.nameManager.unregister(sn);
      return;
    }
    final CompletableFuture<Player> future;
    try {
      future = this.spawnResolved(creator, sn, destination, lifespan, snbt);
    } catch (RuntimeException spawnError) {
      result.completeExceptionally(spawnError);
      return;
    }
    result.whenComplete(
        (ignored, cancelError) -> {
          if (result.isCancelled()) {
            future.cancel(true);
          }
        });
    future.whenComplete(
        (player, spawnError) -> {
          if (spawnError != null) {
            result.completeExceptionally(unwrap(spawnError));
          } else {
            result.complete(player);
          }
        });
  }

  private @NotNull SequenceName resolveSequenceName(
      @NotNull CommandSender creator, @Nullable String name, @Nullable UUID uuid) {
    synchronized (playerList) {
      if (stopping) {
        throw new IllegalStateException("Plugin is disabled");
      }
      this.checkLimit(creator);

      return uuid != null && name != null
          ? nameManager.getSpecifiedName(creator, name, uuid)
          : name == null
              ? nameManager.getRegularName(creator)
              : nameManager.getSpecifiedName(creator, name);
    }
  }

  private static @NotNull Throwable unwrap(@NotNull Throwable error) {
    return error instanceof CompletionException && error.getCause() != null
        ? error.getCause()
        : error;
  }

  private @NotNull CompletableFuture<Player> spawnResolved(
      @NotNull CommandSender creator,
      @NotNull SequenceName sn,
      @NotNull Location destination,
      long lifespan,
      @Nullable String snbt) {
    log.info("UUID of fake player %s is %s".formatted(sn.name(), sn.uuid()));
    Fakeplayer fp;
    try {
      fp = new Fakeplayer(creator, AddressUtils.getAddress(creator), sn, lifespan, snbt);
    } catch (RuntimeException error) {
      nameManager.unregister(sn);
      throw error;
    }
    var spawnCost = config.getEconomySpawnCost();
    var chargeSpawn =
        !(creator instanceof OfflineCreator)
            && !(creator instanceof ConsoleCommandSender)
            && !(config.isEconomyOpExempt() && creator.isOp())
            && economy.shouldCharge(spawnCost);
    var charged = new AtomicBoolean(false);
    synchronized (playerList) {
      if (stopping) {
        this.nameManager.unregister(sn);
        return CompletableFuture.failedFuture(new IllegalStateException("Plugin is disabled"));
      }
      try {
        this.checkLimit(creator);
      } catch (RuntimeException error) {
        this.nameManager.unregister(sn);
        return CompletableFuture.failedFuture(error);
      }
      if (chargeSpawn && !economy.charge(creator, spawnCost)) {
        this.nameManager.unregister(sn);
        return CompletableFuture.failedFuture(
            new CommandException(translatable("fakeplayer.economy.insufficient").color(RED)));
      }
      charged.set(chargeSpawn);
      if (!this.playerList.add(fp)) {
        if (charged.getAndSet(false)) {
          economy.refund(creator.getName(), spawnCost);
        }
        this.nameManager.unregister(sn);
        return CompletableFuture.failedFuture(
            new CommandException(
                translatable("fakeplayer.spawn.error.name.online", text(fp.getName(), GOLD))
                    .color(RED)));
      }
    }
    var target = fp.getPlayer();

    var creatorId = creator instanceof Player player ? player.getUniqueId() : null;
    var future =
        CompletableFuture.supplyAsync(
                () -> {
                  if (stopping) {
                    throw new IllegalStateException("Plugin is disabled");
                  }
                  return featureManager.getUserConfigs(creatorId);
                })
            .thenCompose(
                userConfigs ->
                    Schedulers.callGlobal(
                        Main.getInstance(),
                        () -> {
                          if (stopping) {
                            throw new IllegalStateException("Plugin is disabled");
                          }
                          var preparing = new FakeplayerPreparingEvent(target);
                          Bukkit.getPluginManager().callEvent(preparing);
                          if (preparing.isCancelled()) {
                            throw new CommandException(
                                translatable("fakeplayer.command.spawn.error.cancelled")
                                    .color(RED));
                          }
                          this.dispatchCommandsEarly(fp, this.config.getPreSpawnCommands());
                          var configs = featureManager.getFeatures(creator, userConfigs);
                          var simulationDistance = -1;
                          try {
                            simulationDistance =
                                Integer.parseInt(
                                    configs.get(Feature.simulation_distance).asString());
                          } catch (NumberFormatException ignored) {
                            // 配置库里的脏数据按“沿用世界设置”处理
                          }
                          return new SpawnOption(
                              destination,
                              configs.get(Feature.invulnerable).asBoolean(),
                              configs.get(Feature.collidable).asBoolean(),
                              configs.get(Feature.look_at_entity).asBoolean(),
                              configs.get(Feature.pickup_items).asBoolean(),
                              configs.get(Feature.skin).asBoolean(),
                              configs.get(Feature.replenish).asBoolean(),
                              configs.get(Feature.replace_tools).asBoolean(),
                              configs.get(Feature.autofish).asBoolean(),
                              configs.get(Feature.auto_eat).asBoolean(),
                              configs.get(Feature.wolverine).asBoolean(),
                              simulationDistance);
                        }))
            .thenCompose(fp::spawnAsync)
            .thenApply(ignored -> target);

    var result = new CompletableFuture<Player>();
    result.whenComplete(
        (player, error) -> {
          if (result.isCancelled()) {
            fp.cancelSpawn();
          }
        });
    future.whenComplete(
        (player, error) -> {
          if (error == null && fp.finishSpawn() && result.complete(player)) {
            return;
          }
          var failure =
              error != null ? error : new CancellationException("Fake player spawn cancelled");
          var cleanup =
              target.isOnline()
                  ? removeOnOwner(target, text("Failed to spawn"))
                  : CompletableFuture.<Void>completedFuture(null);
          cleanup.whenComplete(
              (ignored, cleanupError) -> {
                if (cleanupError != null) {
                  failure.addSuppressed(cleanupError);
                  log.warning("Failed to clean up " + fp.getName() + ": " + cleanupError);
                }
                if (charged.getAndSet(false)) {
                  economy.refund(creator.getName(), spawnCost);
                }
                release(fp);
                result.completeExceptionally(failure);
              });
        });
    return result;
  }

  private void release(Fakeplayer fakeplayer) {
    if (playerList.remove(fakeplayer)) {
      nameManager.unregister(fakeplayer.getSequenceName());
    }
  }

  /**
   * 重命名假人。
   *
   * <p>名称与 UUID 绑定 (见 {@link NameManager}), 所以重命名实际上是「换一个 UUID 重新召唤」: 先把旧假人下线, 把背包 / 成就 / 统计 /
   * 皮肤搬到新 UUID 下, 再在原位置、按原寿命重新召唤。旧名称的绑定会被解除, 否则用旧名称再召唤会把旧数据带回来。
   *
   * @param operator 命令执行者
   * @param oldName 旧名称
   * @param newName 新名称 (未经规范化的原始名称, 由 {@link NameManager} 统一校验与加前缀)
   * @param force 新名称已被占用时是否强制接管 (会移除占用该名称的假人)
   * @return 重命名后的假人
   */
  public @NotNull CompletableFuture<Player> renameAsync(
      @NotNull CommandSender operator,
      @NotNull String oldName,
      @NotNull String newName,
      boolean force) {
    if (stopping) {
      return CompletableFuture.failedFuture(new IllegalStateException("Plugin is disabled"));
    }

    var target = this.playerList.getByName(oldName);
    if (target == null) {
      return CompletableFuture.failedFuture(
          new CommandException(
              translatable("fakeplayer.command.not-exists", text(oldName, GOLD)).color(RED)));
    }
    if (!operator.isOp()
        && !(operator instanceof ConsoleCommandSender)
        && !target.isCreatedBy(operator)) {
      return CompletableFuture.failedFuture(
          new CommandException(
              translatable("fakeplayer.command.not-owner", text(oldName, GOLD)).color(RED)));
    }
    // 先校验名称, 再处理占用者: 名称非法 (超长 / 非法字符 / 与在线玩家重名) 时不能已经把人删了,
    // 否则一条拼错的命令会顺手移除一个无关的假人。校验会加上 name-prefix, 后面的占用判断也用这个全名,
    // 否则配了前缀时永远匹配不到占用者。
    final String validated;
    try {
      validated = nameManager.validateName(newName);
    } catch (RuntimeException e) {
      return CompletableFuture.failedFuture(e);
    }

    if (target.getName().equalsIgnoreCase(validated)) {
      return CompletableFuture.completedFuture(target.getPlayer());
    }

    // 目标名称被另一个在线假人占着
    var occupant = this.playerList.getByName(validated);
    if (occupant != null) {
      if (!force) {
        return CompletableFuture.failedFuture(
            new CommandException(
                translatable("fakeplayer.command.rename.error.exists", text(validated, GOLD))
                    .color(RED)));
      }
      this.remove(occupant.getName(), "renamed to " + oldName);
      // remove(occupant) 只 unregister 序列名, 不会解除「名称 -> UUID」绑定。
      // 不释放的话, 下面的 getSpecifiedName 会直接复用占用者的旧 UUID,
      // 导致新假人顶着被接管者的身份, 玩家数据也会被迁移覆盖。与下线假人分支保持一致。
      nameManager.releaseName(newName);
    } else if (nameManager.isNameBound(newName)) {
      // 目标名称有历史记录 (已经下线的假人), 需要 force 才能接管
      if (!force) {
        return CompletableFuture.failedFuture(
            new CommandException(
                translatable("fakeplayer.command.rename.error.exists-hint", text(validated, GOLD))
                    .color(RED)));
      }
      nameManager.releaseName(newName);
    }

    // 先校验并绑定新名称: 名称非法或与真实玩家冲突时直接失败, 旧假人不受影响
    SequenceName newSequence;
    try {
      newSequence = nameManager.getSpecifiedName(target.getCreator(), newName);
    } catch (RuntimeException e) {
      return CompletableFuture.failedFuture(e);
    }

    var creator = target.getCreator();
    var oldUuid = target.getUUID();
    var oldKey = target.getName();
    var location = target.getPlayer().getLocation().clone();
    var lifespan = target.getRemainingLifespan();

    return removeOnOwner(target.getPlayer(), text("renamed to " + newSequence.name()))
        .thenRunAsync(
            () -> {
              // 玩家数据都在主世界目录下, 与假人当前所在维度无关
              var world = Bukkit.getWorlds().get(0);
              PlayerDataMigration.migrate(world, oldUuid, newSequence.uuid());
              skinRepository.updatePlayerId(oldUuid, newSequence.uuid());
              nameManager.releaseName(oldKey);
            })
        .thenCompose(
            ignored -> this.spawnAsync(creator, newName, location, lifespan, newSequence.uuid()));
  }

  /**
   * 获取一个假人
   *
   * @param creator 创建者
   * @param name 假人名称
   * @return 假人
   */
  public @Nullable Player get(@NotNull CommandSender creator, @NotNull String name) {
    var fake = this.playerList.getByName(name);
    return fake != null && fake.isCreatedBy(creator) ? fake.getPlayer() : null;
  }

  /**
   * 根据名称获取假人
   *
   * @param name 名称
   * @return 假人
   */
  public @Nullable Player get(@NotNull String name) {
    var fake = this.playerList.getByName(name);
    return fake == null ? null : fake.getPlayer();
  }

  /**
   * 让指定假人重生并恢复 tick 调度。
   *
   * @return 目标不是假人、未死亡或重生失败时返回 false
   */
  public boolean respawn(@NotNull Player target) {
    var fake = this.playerList.getByUUID(target.getUniqueId());
    return fake != null && fake.respawn();
  }

  /** 暂停或恢复假人的 tick 与动作执行。 */
  public void setTicking(@NotNull Player target, boolean ticking) {
    var fake = this.playerList.getByUUID(target.getUniqueId());
    if (fake != null) {
      fake.setTicking(ticking);
    }
  }

  /**
   * 获取一个假人的创建者, 如果这个玩家不是假人, 则为 {@code null}
   *
   * @param target 假人
   * @return 假人的创建者
   */
  public @Nullable String getCreatorName(@NotNull Player target) {
    var fake = this.playerList.getByUUID(target.getUniqueId());
    return fake == null ? null : fake.getCreator().getName();
  }

  /**
   * 获取假人的创建者
   *
   * @param target 假人
   * @return 创建者
   */
  public @Nullable CommandSender getCreator(@NotNull Player target) {
    var fake = this.playerList.getByUUID(target.getUniqueId());
    if (fake == null) {
      return null;
    }
    var creator = fake.getCreator();
    return creator instanceof Player p ? Bukkit.getPlayer(p.getUniqueId()) : creator;
  }

  /**
   * 根据名称删除假人
   *
   * @param name 名称
   * @param reason 原因
   * @return 是否删除成功
   */
  public boolean remove(@NotNull String name, @Nullable String reason) {
    return this.remove(name, reason == null ? null : text(reason));
  }

  /**
   * 根据名称删除假人
   *
   * @param name 名称
   * @param reason 原因
   * @return 是否移除成功
   */
  public boolean remove(@NotNull String name, @Nullable Component reason) {
    var fakeplayer = playerList.getByName(name);
    if (fakeplayer != null && fakeplayer.cancelSpawn()) {
      return true;
    }
    var target = fakeplayer == null ? findGhost(name) : fakeplayer.getPlayer();
    if (target == null) {
      return false;
    }
    removeOnOwner(target, reason);
    return true;
  }

  private boolean isOwningThread(Player target) {
    return Platforms.current().isSpigot()
        ? Bukkit.isPrimaryThread()
        : Bukkit.isOwnedByCurrentRegion(target);
  }

  private CompletableFuture<Void> removeOnOwner(Player target, @Nullable Component reason) {
    if (stopping || !Main.getInstance().isEnabled() || isOwningThread(target)) {
      removeOnline(target, reason);
      return CompletableFuture.completedFuture(null);
    }
    try {
      return Schedulers.callEntity(Main.getInstance(), target, () -> removeOnline(target, reason))
          .whenComplete(
              (ignored, error) -> {
                if (error != null) {
                  if (stopping || !Main.getInstance().isEnabled() || isOwningThread(target)) {
                    log.warning("Failed to schedule removal of " + target.getName() + ": " + error);
                    removeOnline(target, reason);
                  } else {
                    log.warning(
                        "Failed to schedule removal of "
                            + target.getName()
                            + " (skipping off-thread cleanup): "
                            + error);
                    releaseIfOffline(target);
                  }
                }
              });
    } catch (RuntimeException error) {
      if (stopping || !Main.getInstance().isEnabled() || isOwningThread(target)) {
        log.warning("Failed to schedule removal of " + target.getName() + ": " + error);
        removeOnline(target, reason);
      } else {
        log.warning(
            "Failed to schedule removal of "
                + target.getName()
                + " (skipping off-thread cleanup): "
                + error);
        releaseIfOffline(target);
      }
      return CompletableFuture.completedFuture(null);
    }
  }

  private void releaseIfOffline(Player target) {
    if (!target.isOnline()) {
      var fakeplayer = playerList.getByUUID(target.getUniqueId());
      if (fakeplayer != null && fakeplayer.getPlayer() == target) {
        release(fakeplayer);
      }
    }
  }

  private void removeOnline(Player target, @Nullable Component reason) {
    if (target.isConnected()) {
      try {
        target.kick(
            textOfChildren(text(REMOVAL_REASON_PREFIX), reason == null ? text("removed") : reason));
      } catch (IllegalStateException | UnsupportedOperationException error) {
        log.warning("Failed to kick " + target.getName() + ": " + error);
      }
    }
    var fakeplayer = playerList.getByUUID(target.getUniqueId());
    try {
      if (target.isOnline() && Bukkit.getPlayer(target.getUniqueId()) == target) {
        removeFromServer(target);
      }
    } catch (IllegalStateException | UnsupportedOperationException error) {
      log.warning("Failed to remove " + target.getName() + " from server: " + error);
    } finally {
      if (fakeplayer != null && fakeplayer.getPlayer() == target) {
        release(fakeplayer);
      }
    }
  }

  /**
   * 在服务器真实在线玩家列表中按名称查找幽灵假人 (内部列表已丢失记录的假人实体)。
   *
   * @param name 名称
   * @return 命中的假人玩家, 不存在或不是假人则返回 {@code null}
   */
  private @Nullable Player findGhost(@NotNull String name) {
    for (var player : Bukkit.getOnlinePlayers()) {
      if (player.getName().equalsIgnoreCase(name) && MetadataKeys.getSpawnedAt(player) != null) {
        return player;
      }
    }
    return null;
  }

  /**
   * 移除所有假人
   *
   * @return 移除的假人数量
   */
  public int removeAll(@Nullable String reason) {
    return this.removeAll(reason, player -> true);
  }

  /** 移除满足条件的假人; 保留幽灵清理逻辑, 供 HTTP 批量接口跳过受限假人。 */
  public int removeAll(@Nullable String reason, @NotNull Predicate<Player> filter) {
    // 内部列表中的假人
    var targets = new java.util.ArrayList<>(getAll());
    var known = new HashSet<UUID>();
    for (var target : targets) {
      known.add(target.getUniqueId());
    }
    // 补齐服务器真实在线玩家里、内部列表丢失记录的假人 (幽灵)
    for (var player : Bukkit.getOnlinePlayers()) {
      if (MetadataKeys.getSpawnedAt(player) != null && known.add(player.getUniqueId())) {
        targets.add(player);
      }
    }
    targets.removeIf(target -> !filter.test(target));

    for (var target : targets) {
      try {
        var fakeplayer = playerList.getByUUID(target.getUniqueId());
        if (fakeplayer == null || !fakeplayer.cancelSpawn() || (stopping && target.isOnline())) {
          removeOnOwner(target, reason == null ? null : text(reason));
        }
      } catch (RuntimeException error) {
        log.warning("Failed to remove " + target.getName() + ": " + error);
      }
    }
    return targets.size();
  }

  /**
   * @return 获取所有假人
   */
  public @NotNull List<Player> getAll() {
    return this.playerList.getAllPlayers();
  }

  /**
   * @param predicate 筛选条件
   * @return 经过筛选的假人
   */
  public @NotNull List<Player> getAll(@Nullable Predicate<Player> predicate) {
    var players = this.playerList.getAllPlayers();
    if (predicate == null) {
      return players;
    }
    return players.stream().filter(predicate).toList();
  }

  /**
   * 清理假人
   *
   * @param target 假人
   */
  public void cleanup(@NotNull Player target) {
    var fakeplayer = playerList.getByUUID(target.getUniqueId());
    if (fakeplayer == null || fakeplayer.getPlayer() != target) {
      return;
    }
    PacketEventsCompat.unregisterFakeChannel(target.getUniqueId());
    fakeplayer.cancelSpawn();
    this.aiChatManager.forget(target);
    try {
      if (config.isDropInventoryOnQuiting()) {
        this.nms.createAction(target, ActionType.DROP_INVENTORY, ActionSetting.once()).tick();
      }
    } finally {
      release(fakeplayer);
    }
  }

  /**
   * 通过 NMS 的 {@code PlayerList.remove} 真正注销一名玩家实体。
   *
   * <p>兼容 Leaf 等服务端分支: {@code CraftServer#getServer()} 在 Leaf 上可能直接返回 {@code PlayerList} 本身 (而非
   * {@code MinecraftServer}), 因此优先尝试 {@code getPlayerList()} 方法, 若对象自身就是 {@code PlayerList} 则直接使用。
   *
   * @param player 要注销的 Bukkit 玩家
   */
  private void removeFromServer(@NotNull Player player) {
    try {
      var playerList = resolvePlayerList(Bukkit.getServer());
      if (playerList == null) {
        return;
      }
      var serverPlayer = Reflections.invokePublicMethod(player, "getHandle");
      this.resolvePlayerListMethods(playerList, serverPlayer.getClass());

      var method = this.removeMethod;
      if (method == null) {
        log.warning(
            "未能找到 PlayerList.remove("
                + serverPlayer.getClass().getName()
                + ") 方法, 假人 "
                + player.getName()
                + " 可能未被真正移除");
        return;
      }

      // remove(ServerPlayer) 优先, 回退到 remove(ServerPlayer, String)
      var leaveMessage =
          method.getParameterCount() == 1
              ? method.invoke(playerList, serverPlayer)
              : method.invoke(playerList, serverPlayer, "removed");
      this.broadcastLeaveMessage(playerList, player, leaveMessage);
    } catch (Exception e) {
      log.warning("调用 PlayerList.remove 移除假人 " + player.getName() + " 失败: " + e);
    }
  }

  /** 反射方法只解析一次, 避免每次移除假人都全量扫描方法表 */
  private void resolvePlayerListMethods(
      @NotNull Object playerList, @NotNull Class<?> serverPlayerClass) {
    if (this.playerListMethodsResolved) {
      return;
    }
    synchronized (this) {
      if (this.playerListMethodsResolved) {
        return;
      }
      for (var paramTypes :
          new Class<?>[][] {
            new Class<?>[] {serverPlayerClass}, new Class<?>[] {serverPlayerClass, String.class}
          }) {
        try {
          var method = playerList.getClass().getMethod("remove", paramTypes);
          method.setAccessible(true);
          this.removeMethod = method;
          break;
        } catch (NoSuchMethodException ignored) {
          // 尝试下一签名
        }
      }
      for (var method : playerList.getClass().getMethods()) {
        var paramTypes = method.getParameterTypes();
        if (method.getName().equals("broadcastSystemMessage")
            && paramTypes.length == 2
            && paramTypes[1] == boolean.class) {
          method.setAccessible(true);
          this.broadcastMethod = method;
          break;
        }
      }
      this.playerListMethodsResolved = true;
    }
  }

  /**
   * 补发假人的退出消息。
   *
   * <p>1.20 ~ 1.21 的 {@code PlayerList.remove} 自身会广播退出消息 (返回 String); 26.2 起该广播移到了 {@code
   * ServerGamePacketListenerImpl#removePlayerFromWorld} 中, 而我们移除假人绕过了这条链路, 因此 {@code remove} 返回
   * void 时需要自己补发一条与取消一致的提示。
   */
  private void broadcastLeaveMessage(
      @NotNull Object playerList, @NotNull Player player, @Nullable Object leaveMessage) {
    if (leaveMessage != null && this.invokeBroadcastSystemMessage(playerList, leaveMessage)) {
      return;
    }
    if (this.removeMethod != null && this.removeMethod.getReturnType() == void.class) {
      Bukkit.getServer()
          .sendMessage(translatable("multiplayer.player.left", player.displayName()).color(YELLOW));
    }
  }

  private boolean invokeBroadcastSystemMessage(
      @NotNull Object playerList, @NotNull Object message) {
    var method = this.broadcastMethod;
    if (method == null) {
      return false;
    }
    if (!method.getParameterTypes()[0].isInstance(message)) {
      // 旧版本返回的是 String, 与聊天组件参数不匹配, 说明服务器已经广播过
      return false;
    }
    try {
      method.invoke(playerList, message, false);
    } catch (Exception e) {
      log.warning("广播假人退出消息失败: " + e);
    }
    return true;
  }

  private static @Nullable Object resolvePlayerList(@NotNull org.bukkit.Server server) {
    try {
      var srv = Reflections.invokePublicMethod(server, "getServer");
      try {
        var method = srv.getClass().getMethod("getPlayerList");
        method.setAccessible(true);
        return method.invoke(srv);
      } catch (NoSuchMethodException e) {
        // Leaf 等分支上 getServer() 已直接返回 PlayerList
        return srv;
      }
    } catch (Exception e) {
      return null;
    }
  }

  /**
   * 获取创建者创建的所有假人
   *
   * @param creator 创建者
   * @return 创建者创建的假人
   */
  public @NotNull List<Player> getAll(@NotNull CommandSender creator) {
    return this.getAll(creator, null);
  }

  /**
   * 获取筛选过的创建者创建的假人
   *
   * @param creator 创建者
   * @param predicate 筛选条件
   * @return 假人
   */
  public @NotNull List<Player> getAll(
      @NotNull CommandSender creator, @Nullable Predicate<Player> predicate) {
    var stream =
        this.playerList.getByCreator(creator.getName()).stream().map(Fakeplayer::getPlayer);
    if (predicate != null) {
      stream = stream.filter(predicate);
    }
    return stream.toList();
  }

  public int getSize() {
    return this.playerList.getSize();
  }

  /**
   * 判断一名玩家是否是假人
   *
   * @param target 玩家
   * @return 是否是假人
   */
  public boolean isFake(@NotNull Player target) {
    return this.playerList.getByUUID(target.getUniqueId()) != null;
  }

  /**
   * 判断一名玩家不是假人
   *
   * @param target 玩家
   * @return 是否不是假人
   */
  public boolean isNotFake(@NotNull Player target) {
    return this.playerList.getByUUID(target.getUniqueId()) == null;
  }

  /**
   * 获取 IP 地址创建着多少个假人
   *
   * @param address IP 地址
   * @return 该 IP 地址创建着多少个假人
   */
  public long countByAddress(@NotNull String address) {
    long count = 0;
    for (var fake : this.playerList.getAll()) {
      if (fake.getCreatorIp().equals(address)) {
        count++;
      }
    }
    return count;
  }

  /**
   * 获取这个玩家创建了多少个假人
   *
   * @param creator 玩家
   * @return 创建了多少个假人
   */
  public int countByCreator(@NotNull CommandSender creator) {
    return this.playerList.countByCreator(creator.getName());
  }

  /**
   * 设置玩家当前选择的假人
   *
   * @param creator 玩家
   * @param target 假人
   */
  public void setSelection(@NotNull Player creator, @Nullable Player target) {
    if (target == null) {
      creator.removeMetadata(MetadataKeys.SELECTION, Main.getInstance());
      return;
    }

    if (!this.isFake(target)) {
      return;
    }

    creator.setMetadata(
        MetadataKeys.SELECTION, new FixedMetadataValue(Main.getInstance(), target.getUniqueId()));
  }

  /**
   * 获取当前选中的假人
   *
   * @param creator 创建者
   * @return 选中的假人
   */
  public @Nullable Player getSelection(@NotNull CommandSender creator) {
    if (!(creator instanceof Player p)) {
      return null;
    }
    if (!p.hasMetadata(MetadataKeys.SELECTION)) {
      return null;
    }

    var uuid =
        MetadataUtils.find(Main.getInstance(), p, MetadataKeys.SELECTION, UUID.class)
            .map(MetadataValue::value)
            .map(UUID.class::cast)
            .orElse(null);

    if (uuid == null) {
      return null;
    }

    var target =
        Optional.ofNullable(this.playerList.getByUUID(uuid))
            .map(Fakeplayer::getPlayer)
            .orElse(null);
    if (target == null) {
      this.setSelection(p, null);
    }
    return target;
  }

  /**
   * 以假人身份执行命令
   *
   * @param target 假人
   * @param commands 命令
   */
  public void issueCommands(@NotNull Player target, @NotNull List<String> commands) {
    if (commands.isEmpty()) {
      return;
    }
    if (this.isNotFake(target)) {
      return;
    }

    var p = target.getName();
    var u = target.getUniqueId().toString();
    var c = Objects.requireNonNull(this.getCreatorName(target));
    Schedulers.runFor(
        Main.getInstance(),
        target,
        () -> {
          if (!target.isValid()) {
            return;
          }
          for (var cmd : Commands.formatCommands(target, commands, "%p", p, "%u", u, "%c", c)) {
            if (!target.performCommand(cmd)) {
              log.warning(target.getName() + " failed to execute command: " + cmd);
            } else {
              log.info(target.getName() + " issued command: " + cmd);
            }
          }
        });
  }

  public void dispatchCommandsEarly(@NotNull Fakeplayer fp, @NotNull List<String> commands) {
    if (commands.isEmpty()) {
      return;
    }

    var server = Bukkit.getServer();
    var sender = Bukkit.getConsoleSender();
    var p = fp.getName();
    var u = fp.getUUID().toString();
    var c = fp.getCreator().getName();
    for (var cmd : Commands.formatCommands(fp.getPlayer(), commands, "%p", p, "%u", u, "%c", c)) {
      if (!server.dispatchCommand(sender, cmd)) {
        log.warning("Failed to execute command for %s: ".formatted(p) + cmd);
      } else {
        log.info("Dispatched command: " + cmd);
      }
    }
  }

  /**
   * 以控制台身份对玩家执行命令
   *
   * @param args 参数
   * @param commands 命令
   */
  public void dispatchCommands(@NotNull DispatchCommandArgs args, @NotNull List<String> commands) {
    if (commands.isEmpty()) {
      return;
    }

    Schedulers.global(
        Main.getInstance(),
        () -> {
          var server = Bukkit.getServer();
          var sender = Bukkit.getConsoleSender();

          var p = args.fakeplayerName;
          var u = args.fakeplayerUUID;
          var c = args.creatorName;
          var target = Bukkit.getOfflinePlayer(UUID.fromString(u));
          for (var cmd : Commands.formatCommands(target, commands, "%p", p, "%u", u, "%c", c)) {
            if (!server.dispatchCommand(sender, cmd)) {
              log.warning("Failed to execute command for %s: ".formatted(p) + cmd);
            } else {
              log.info("Dispatched command: " + cmd);
            }
          }
        });
  }

  /**
   * 以控制台身份对玩家执行命令
   *
   * @param player 假人
   * @param commands 命令
   */
  public void dispatchCommands(@NotNull Player player, @NotNull List<String> commands) {
    var creatorName = this.getCreatorName(player);
    if (creatorName == null) {
      // 重复退出事件或幽灵假人: 内部列表已无记录, 无法替换 %c, 直接跳过
      return;
    }
    this.dispatchCommands(
        new DispatchCommandArgs(player.getName(), player.getUniqueId().toString(), creatorName),
        commands);
  }

  @AllArgsConstructor
  public static class DispatchCommandArgs {
    public String fakeplayerName, fakeplayerUUID, creatorName;
  }

  /**
   * 检测限制, 不满足条件则抛出异常
   *
   * @param creator 创建者
   */
  private void checkLimit(@NotNull CommandSender creator) throws CommandException {
    if (creator.isOp()) {
      return;
    }

    if (this.playerList.getSize() >= this.config.getServerLimit()) {
      throw new CommandException(translatable("fakeplayer.command.spawn.error.server-limit"));
    }

    // 动态 TPS 上限: 只收紧玩家自己的上限, 不改配置文件
    var limit = this.tpsLimiter.effectiveLimit(creator);
    var tpsLimited = this.tpsLimiter.getReduction() > 0;
    if (this.playerList.countByCreator(creator.getName()) >= limit) {
      throw new CommandException(
          translatable(
              tpsLimited
                  ? "fakeplayer.command.spawn.error.tps-limit"
                  : "fakeplayer.command.spawn.error.player-limit"));
    }

    if (this.config.isDetectIp()
        && this.countByAddress(AddressUtils.getAddress(creator))
            >= this.tpsLimiter.effectiveLimit()) {
      throw new CommandException(
          translatable(
              tpsLimited
                  ? "fakeplayer.command.spawn.error.tps-limit"
                  : "fakeplayer.command.spawn.error.ip-limit"));
    }
  }

  public void onDisable() {
    synchronized (playerList) {
      this.stopping = true;
    }
    // 关闭名称解析线程并等它退出, 避免 Main 随后关掉 Hikari 数据源后后台仍在跑 JDBC, 也避免重载泄漏线程
    this.nameResolver.shutdown();
    try {
      if (!this.nameResolver.awaitTermination(3, java.util.concurrent.TimeUnit.SECONDS)) {
        this.nameResolver.shutdownNow();
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      this.nameResolver.shutdownNow();
    }
    this.autoScheduleManager.shutdown();
    this.tpsLimiter.shutdown();
    Exceptions.suppress(Main.getInstance(), () -> this.removeAll("Plugin disabled"));
  }
}
