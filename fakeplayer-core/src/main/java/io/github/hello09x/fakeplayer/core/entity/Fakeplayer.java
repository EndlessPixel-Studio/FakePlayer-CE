/*
 * Modified by yigemingzii, August 2026
 * - Registered fake channels across PacketEvents copies during spawn
 */
package io.github.hello09x.fakeplayer.core.entity;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.*;

import io.github.hello09x.devtools.command.exception.CommandException;
import io.github.hello09x.devtools.core.utils.WorldUtils;
import io.github.hello09x.fakeplayer.api.event.FakeplayerConnectedEvent;
import io.github.hello09x.fakeplayer.api.event.FakeplayerSpawnedEvent;
import io.github.hello09x.fakeplayer.api.spi.*;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.compat.PacketEventsCompat;
import io.github.hello09x.fakeplayer.core.compat.login.LoginCompatManager;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.config.PreventKicking;
import io.github.hello09x.fakeplayer.core.constant.MetadataKeys;
import io.github.hello09x.fakeplayer.core.listener.SpawnTeleportGuard;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerAutoEatManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerAutofishManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerReplenishManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerSkinManager;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.manager.naming.NameManager;
import io.github.hello09x.fakeplayer.core.manager.naming.SequenceName;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.util.Attributes;
import io.github.hello09x.fakeplayer.core.util.InternalAddressGenerator;
import io.github.hello09x.fakeplayer.core.util.OfflineCreator;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.net.InetAddress;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.Getter;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.metadata.FixedMetadataValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.UnknownNullability;

public class Fakeplayer {

  private static final InternalAddressGenerator ipGen = new InternalAddressGenerator();
  private final FakeplayerConfig config;
  private final NMSBridge bridge;
  private final FakeplayerSkinManager skinManager;
  private final FakeplayerReplenishManager replenishManager;
  private final FakeplayerAutofishManager autofishManager;
  private final FakeplayerAutoEatManager autoEatManager;
  private final LoginCompatManager loginCompatManager;
  private final ActionManager actionManager;

  @NotNull private final NameManager nameManager;

  @NotNull @Getter private final CommandSender creator;

  @NotNull @Getter private final NMSServerPlayer handle;

  @NotNull @Getter private final Player player;

  @NotNull @Getter private final String creatorIp;

  @NotNull @Getter private final SequenceName sequenceName;

  @NotNull private final FakeplayerTicker ticker;

  @Getter @NotNull private final String name;

  @NotNull private final UUID uuid;

  @Getter @UnknownNullability private volatile NMSNetwork network;

  private final AtomicBoolean spawnStarted = new AtomicBoolean();
  private final CompletableFuture<Void> spawnCancellation = new CompletableFuture<>();
  private boolean spawnPending = true;

  @Getter private volatile boolean ticking = true;

  /** 初始延迟 (ping), 负数表示不模拟 */
  private volatile int firstPing = -1;

  /** 当前延迟, 会在初始值附近小幅波动 (仅用于显示) */
  private volatile int currentPing = -1;

  /** 手动 /fp setping 后不再参与自动波动 */
  private volatile boolean pingManuallySet;

  /**
   * @param creator 创建者
   * @param creatorIp 创建者 IP
   * @param sequenceName 序列名
   * @param lifespan 存活时间
   */
  public Fakeplayer(
      @NotNull CommandSender creator,
      @NotNull String creatorIp,
      @NotNull SequenceName sequenceName,
      long lifespan) {
    this(creator, creatorIp, sequenceName, lifespan, null);
  }

  public Fakeplayer(
      @NotNull CommandSender creator,
      @NotNull String creatorIp,
      @NotNull SequenceName sequenceName,
      long lifespan,
      @Nullable String snbt) {
    var injector = Main.getInjector();
    this.config = injector.getInstance(FakeplayerConfig.class);
    this.bridge = injector.getInstance(NMSBridge.class);
    this.skinManager = injector.getInstance(FakeplayerSkinManager.class);
    this.replenishManager = injector.getInstance(FakeplayerReplenishManager.class);
    this.autofishManager = injector.getInstance(FakeplayerAutofishManager.class);
    this.autoEatManager = injector.getInstance(FakeplayerAutoEatManager.class);
    this.loginCompatManager = injector.getInstance(LoginCompatManager.class);
    this.actionManager = injector.getInstance(ActionManager.class);
    this.nameManager = injector.getInstance(NameManager.class);

    this.name = sequenceName.name();
    this.uuid = sequenceName.uuid();

    this.creator = creator;
    this.creatorIp = creatorIp;
    this.sequenceName = sequenceName;
    this.handle = bridge.fromServer(Bukkit.getServer()).newPlayer(uuid, name, snbt);
    this.player = handle.getPlayer();

    this.ticker = new FakeplayerTicker(this, lifespan);
    this.player.setPersistent(config.isPersistData());
    this.player.setSleepingIgnored(true);
    this.handle.setPlayBefore(); // 可避免一些插件的第一次入服欢迎信息
    if (!config.isAdvancements()) {
      this.handle.disableAdvancements(Main.getInstance()); // 不授予成就, 也不播报
    }
  }

  public void setTicking(boolean ticking) {
    this.ticking = ticking;
  }

  /**
   * 让已死亡的假人重生。
   *
   * @return 假人未死亡或重生失败时返回 false
   */
  public boolean respawn() {
    if (!this.player.isDead()) {
      return false;
    }
    this.bridge.fromPlayer(this.player).respawn();
    this.ticker.restart();
    return true;
  }

  /** 按配置为假人设置初始延迟 (ping) */
  private void applyConfiguredPing() {
    var pings = config.getCustomPing();
    if (pings == null || pings.isEmpty()) {
      return;
    }

    var ping =
        pings.size() == 1
            ? pings.get(0)
            : ThreadLocalRandom.current().nextInt(pings.get(0), pings.get(1) + 1);
    this.setPing(ping, false);
  }

  /**
   * 设置假人显示使用的延迟 (ping)，并锁定自动波动
   *
   * @param ping 延迟 (毫秒), 负数表示改回使用服务端计算出的真实值
   */
  public void setPing(int ping) {
    this.setPing(ping, true);
  }

  private void setPing(int ping, boolean manual) {
    this.firstPing = ping;
    this.currentPing = ping;
    this.pingManuallySet = manual;
    this.pushPing(ping, true);
  }

  /** 让延迟在配置区间内小幅波动，避免 Tab 列表里一直显示同一个固定值 */
  public void updateDynamicPing() {
    if (this.pingManuallySet) {
      return;
    }
    var pings = config.getCustomPing();
    if (pings == null || pings.isEmpty()) {
      return;
    }
    var min = pings.get(0);
    var max = pings.size() == 1 ? pings.get(0) : pings.get(1);
    if (min < 0 || max < 0) {
      return;
    }

    var step = config.getCustomPingDynamicStep();
    var next = this.currentPing + ThreadLocalRandom.current().nextInt(-step, step + 1);
    next = Math.max(min, Math.min(max, next));
    if (next == this.currentPing) {
      return;
    }

    this.currentPing = next;
    this.pushPing(next, config.isCustomPingDynamicBroadcast());
  }

  private void pushPing(int ping, boolean broadcast) {
    var network = this.network;
    if (network == null) {
      return;
    }

    network.getServerGamePacketListener().setPing(ping, broadcast);
  }

  /** 让假人诞生 */
  public CompletableFuture<Void> spawnAsync(@NotNull SpawnOption option) {
    if (!spawnStarted.compareAndSet(false, true)) {
      return CompletableFuture.failedFuture(new IllegalStateException("Spawn already started"));
    }
    var destination = option.spawnAt().clone();
    var address = ipGen.next();
    var plugin = Main.getInstance();
    var guard = Main.getInjector().getInstance(SpawnTeleportGuard.class);
    var result = new CompletableFuture<Void>();
    result.whenComplete(
        (ignored, error) -> {
          if (result.isCancelled()) {
            cancelSpawn();
          }
        });
    Schedulers.callAsync(
            Main.getInstance(),
            () -> {
              checkSpawnActive();
              if (!loginCompatManager.prepare(player, address)) {
                throw new CommandException(
                    text("Could not prepare login compatibility for fake player " + name));
              }

              checkSpawnActive();
              var event = this.callPreLoginEvent(address);
              if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
                throw new CommandException(
                    translatable(
                            "fakeplayer.command.spawn.error.disallowed",
                            text(player.getName(), WHITE),
                            event.kickMessage())
                        .color(RED));
              }
              checkSpawnActive();
              if (!loginCompatManager.afterPreLogin(player)) {
                throw new CommandException(
                    text("Could not complete login compatibility for fake player " + name));
              }
            })
        .thenCompose(
            ignored -> {
              checkSpawnActive();
              var placement = this.player.getLocation().clone();
              return Schedulers.callAtLoaded(
                  plugin,
                  placement,
                  spawnCancellation,
                  () -> placeAndTeleport(option, placement, destination, address, guard));
            })
        .thenCompose(teleport -> teleport)
        .thenCompose(
            ignored ->
                Schedulers.callEntity(
                    plugin,
                    player,
                    () -> {
                      checkSpawnActive();
                      this.handle.markClientLoaded();
                      if (option.simulationDistance() >= 0) {
                        this.player.setSimulationDistance(option.simulationDistance());
                      }
                      Attributes.sanitizeMovementSpeed(player, Main.getInstance().getLogger());
                      var arrivedAt = player.getLocation();
                      arrivedAt
                          .getWorld()
                          .playSound(arrivedAt, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.0F);
                      applySpawnFeatures(option);
                      this.ticker.run();
                      Bukkit.getPluginManager().callEvent(new FakeplayerSpawnedEvent(this.player));
                    }))
        .whenComplete(
            (ignored, error) -> {
              guard.end(player);
              if (error == null) {
                result.complete(null);
                return;
              }
              PacketEventsCompat.unregisterFakeChannel(this.uuid);
              if (!player.isOnline()) {
                try {
                  player.removeMetadata(MetadataKeys.SPAWNED_AT, plugin);
                  loginCompatManager.cleanup(player);
                } catch (RuntimeException cleanupError) {
                  error.addSuppressed(cleanupError);
                }
              }
              result.completeExceptionally(error);
            });
    return result;
  }

  private CompletableFuture<Void> placeAndTeleport(
      SpawnOption option,
      Location placement,
      Location destination,
      InetAddress address,
      SpawnTeleportGuard guard) {
    checkSpawnActive();
    var network = bridge.createNetwork(address);
    this.network = network;
    PacketEventsCompat.registerFakeChannel(this.uuid, network.getChannel());
    this.player.setMetadata(
        MetadataKeys.SPAWNED_AT,
        new FixedMetadataValue(Main.getInstance(), Bukkit.getCurrentTick()));
    var event = this.callLoginEvent(address);
    if (event.getResult() != PlayerLoginEvent.Result.ALLOWED
        && config.getPreventKicking().ordinal() < PreventKicking.ON_SPAWNING.ordinal()) {
      throw new CommandException(
          translatable(
              "fakeplayer.command.spawn.error.disallowed",
              RED,
              text(player.getName(), WHITE),
              event.kickMessage()));
    }

    if (config.isDropInventoryOnQuiting() && !nameManager.isRealPlayerUUID(this.uuid)) {
      // 跨服背包同步插件可能导致假人既丢弃了一份到地上，在重新生成的时候又回来了
      // 因此在生成的时候清空一次背包
      // 但无法解决登陆后延迟同步背包的情况
      // 如果该假人使用了真实玩家的 UUID(已玩过), 则保留其原有数据, 不清空背包
      this.player.getInventory().clear();
    }

    this.player.setInvulnerable(option.invulnerable());
    this.player.setCollidable(option.collidable());
    this.player.setCanPickupItems(option.pickupItems());
    checkSpawnActive();
    var current = this.player.getLocation();
    if (Platforms.current().isPaper()
        && (!sameChunk(placement, current) || !Bukkit.isOwnedByCurrentRegion(current))) {
      throw new IllegalStateException(
          "Fake player placement must run in the region owning its location");
    }
    var intermediate = spawnTeleportBridge(current, destination);
    guard.begin(player, intermediate, destination);
    checkSpawnActive();
    PacketEventsCompat.registerFakeChannel(this.uuid, network.getChannel());
    network.placeNewPlayer(Bukkit.getServer(), player, handle);
    Bukkit.getPluginManager().callEvent(new FakeplayerConnectedEvent(this.player));
    this.applyConfiguredPing();
    this.player.setHealth(
        Optional.ofNullable(this.player.getAttribute(Attributes.maxHealth()))
            .map(AttributeInstance::getValue)
            .orElse(20D)); // 恢复生命值
    this.player.setFoodLevel(20);
    this.setupName();
    this.handle.setupClientOptions(); // 处理皮肤设置问题

    checkSpawnActive();
    return this.teleportToSpawnpoint(intermediate, destination);
  }

  private void applySpawnFeatures(SpawnOption option) {
    if (option.lookAtEntity()) {
      actionManager.setAction(
          player, ActionType.LOOK_AT_NEAREST_ENTITY, ActionSetting.continuous());
    }
    if (option.skin()) {
      skinManager.useDefaultSkin(creator, player);
    }
    if (option.replenish()) {
      replenishManager.setReplenish(player, true);
    }
    if (option.replaceTools()) {
      replenishManager.setReplaceTools(player, true);
    }
    if (option.autofish()) {
      autofishManager.setAutofish(player, true);
    }
    if (option.autoEat()) {
      autoEatManager.setAutoEat(player, true);
    }
  }

  public synchronized boolean cancelSpawn() {
    if (!spawnPending) {
      return false;
    }
    this.spawnCancellation.complete(null);
    return true;
  }

  public synchronized boolean finishSpawn() {
    this.spawnPending = false;
    return !spawnCancellation.isDone();
  }

  private void checkSpawnActive() {
    if (spawnCancellation.isDone()) {
      throw new CancellationException("Fake player spawn cancelled");
    }
  }

  private static boolean sameChunk(Location first, Location second) {
    return first.getWorld().equals(second.getWorld())
        && (first.getBlockX() >> 4) == (second.getBlockX() >> 4)
        && (first.getBlockZ() >> 4) == (second.getBlockZ() >> 4);
  }

  /**
   * 将假人传送到指定位置
   *
   * @param to 目标位置
   */
  private @Nullable Location spawnTeleportBridge(Location from, Location to) {
    if (!from.getWorld().equals(to.getWorld())) {
      return null;
    }
    var otherWorld = WorldUtils.getOtherWorld(from.getWorld());
    if (otherWorld != null) {
      return otherWorld.getSpawnLocation();
    }
    this.creator.sendMessage(
        translatable(
                "fakeplayer.command.spawn.error.no-mob-spawning-ability",
                text(player.getName(), WHITE))
            .color(GRAY));
    return null;
  }

  private CompletableFuture<Void> teleportToSpawnpoint(
      @Nullable Location intermediate, Location to) {
    var arrival =
        intermediate == null
            ? teleport(to)
            : teleport(intermediate)
                .thenCompose(
                    success -> {
                      if (!success) {
                        return CompletableFuture.completedFuture(false);
                      }
                      return Schedulers.callEntity(Main.getInstance(), player, () -> teleport(to))
                          .thenCompose(next -> next);
                    });
    return arrival.thenAccept(
        success -> {
          if (!success) {
            throw new CommandException(
                translatable(
                    "fakeplayer.command.spawn.error.teleport-failed",
                    text(player.getName(), WHITE)));
          }
        });
  }

  private CompletableFuture<Boolean> teleport(Location location) {
    checkSpawnActive();
    // Time out our stage without completing or cancelling the server's own future.
    return this.player.teleportAsync(location).copy().orTimeout(30, TimeUnit.SECONDS);
  }

  public boolean isOnline() {
    return this.player.isOnline();
  }

  public int getTickCount() {
    return handle.getTickCount();
  }

  private @NotNull AsyncPlayerPreLoginEvent callPreLoginEvent(@NotNull InetAddress address) {
    var event = new AsyncPlayerPreLoginEvent(this.name, address, this.uuid);
    Bukkit.getPluginManager().callEvent(event);
    return event;
  }

  private @NotNull PlayerLoginEvent callLoginEvent(@NotNull InetAddress address) {
    var event = new PlayerLoginEvent(player, address.getHostAddress(), address);
    Bukkit.getPluginManager().callEvent(event);
    return event;
  }

  /**
   * 判断是否是创建者
   *
   * <p>如果玩家下线再重新登陆, entityID 将会不一样导致 {@link Object#equals(Object)} 返回 {@code false}
   *
   * @param sender 命令执行者
   * @return 是否是创建者
   */
  public boolean isCreatedBy(@NotNull CommandSender sender) {
    if (this.creator instanceof Player pc && sender instanceof Player ps) {
      return pc.getUniqueId().equals(ps.getUniqueId());
    }
    // 服务器重启恢复 (restore-on-start) 的假人, 创建者以 OfflineCreator 代理记录;
    // 代理类与真实 Player 的类永不相等, 旧逻辑会把它判给任何人都不是,
    // 导致非 OP 创建者重启后无法用 /fp use|kill <名称> 操作自己恢复的假人。
    // 此处改为按名称匹配, 与 FakeplayerList 按创建者名称归组 (getAll) 的语义保持一致。
    if (this.creator instanceof OfflineCreator oc) {
      return oc.getName().equals(sender.getName());
    }
    return creator.getClass() == sender.getClass() && creator.getName().equals(sender.getName());
  }

  public @NotNull UUID getUUID() {
    return uuid;
  }

  /**
   * 剩余存活时间 (毫秒), 便于重命名后按原寿命重建。
   *
   * @return 剩余毫秒数; {@link FakeplayerTicker#NON_REMOVE_AT} 表示不会定时移除
   */
  public long getRemainingLifespan() {
    return this.ticker.getRemainingLifespan();
  }

  private void setupName() {
    var displayName =
        text(
            player.getName(),
            config.getNameStyleColor(),
            config.getNameStyleDecorations().toArray(new TextDecoration[0]));
    player.playerListName(displayName);
    player.displayName(displayName);
    player.customName(displayName);
  }
}
