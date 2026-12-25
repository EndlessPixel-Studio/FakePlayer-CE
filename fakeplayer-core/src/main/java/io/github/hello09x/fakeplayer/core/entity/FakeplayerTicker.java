package io.github.hello09x.fakeplayer.core.entity;

import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerReplenishManager;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;

public class FakeplayerTicker {

  public static final long NON_REMOVE_AT = -1;

  @NotNull private final ActionManager actionManager;

  @NotNull private final FakeplayerManager manager;

  @NotNull private final FakeplayerReplenishManager replenishManager;

  @NotNull private final FakeplayerConfig config;

  @NotNull private final Fakeplayer player;

  /** 分片序号, 用于每 tick 实体运算预算 (#198) */
  private final long ordinal;

  /**
   * 移除时间
   *
   * <p>如果不需要定时移除则为 0
   */
  private final long removeAt;

  /** 是否是第一次 tick */
  private volatile boolean firstTick;

  /** 调度器自身的触发计数: 不受实体运算预算节流影响 */
  private long scheduledTicks;

  /** 实体调度任务句柄 (Folia) */
  private volatile TaskHandle task;

  public FakeplayerTicker(@NotNull Fakeplayer player, long lifespan) {
    this.player = player;
    this.removeAt = lifespan > 0 ? System.currentTimeMillis() + lifespan : NON_REMOVE_AT;
    this.firstTick = true;
    // 热路径一次性注入, 避免每个 tick 都走 Guice 容器查找
    var injector = Main.getInjector();
    this.actionManager = injector.getInstance(ActionManager.class);
    this.manager = injector.getInstance(FakeplayerManager.class);
    this.replenishManager = injector.getInstance(FakeplayerReplenishManager.class);
    this.config = injector.getInstance(FakeplayerConfig.class);
    this.ordinal = FakeplayerTickBudget.nextOrdinal();
  }

  /**
   * 启动周期性 tick。
   *
   * <p>使用实体调度器, 保证在假人所属区域线程执行 (Folia 兼容); 假人被移除后任务自动停止。
   */
  public void run() {
    this.task =
        Schedulers.entityTimer(Main.getInstance(), this.player.getPlayer(), 0, 1, this::tick);
  }

  /**
   * 重新调度 tick 任务。
   *
   * <p>26.x 的 respawn 会先把玩家实体从世界移除再原地加回，实体调度器会因此取消旧任务， 导致重生后的假人不再执行 {@code doTick()}（没有重力、不响应动作）。
   */
  public void restart() {
    this.cancel();
    this.run();
  }

  /**
   * 剩余存活时间, 用于重命名等需要重建假人的场景。
   *
   * @return 剩余毫秒数; {@link #NON_REMOVE_AT} 表示不会定时移除
   */
  public long getRemainingLifespan() {
    if (this.removeAt == NON_REMOVE_AT) {
      return NON_REMOVE_AT;
    }
    return Math.max(0L, this.removeAt - System.currentTimeMillis());
  }

  private void tick() {
    if (!player.isOnline()) {
      this.cancel();
      return;
    }

    // NMS tickCount 受实体运算分片预算影响, 不能用它的 %20 判断寿命与周期维护
    long tickNo = this.scheduledTicks++;
    if (this.removeAt != NON_REMOVE_AT && System.currentTimeMillis() > removeAt) {
      this.manager.remove(player.getName(), "lifespan ends");
      this.cancel();
      return;
    }

    if (!this.player.isTicking()) {
      return;
    }

    var bukkitPlayer = this.player.getPlayer();

    // 周期性处理磨损工具，作为耐久事件之外的兜底检查。
    if (tickNo % 20 == 0) {
      if (replenishManager.isReplaceTools(bukkitPlayer)) {
        replenishManager.replaceWornTool(bukkitPlayer);
      }
      if (replenishManager.isReplenish(bukkitPlayer)) {
        replenishManager.replenishTools(bukkitPlayer);
      }
    }

    // 真实的玩家是通过 ServerGamePacketListenerImpl#tick() 进行时刻运算的
    // 这个方法会修复第一次 tick 坐标错误的问题
    // 但是这个方法会导致强制修正坐标为客户端坐标, 然而假人的连接并不会发送任何坐标
    // 因此这里自行修复第一次 tick 的坐标, 并直接调用 ServerPlayer#doTick() 来进行时刻运算
    if (this.firstTick) {
      this.doFirstTick();
    } else {
      if (FakeplayerTickBudget.shouldTick(
          this.config.getEntityTickPerTickLimit(),
          this.ordinal,
          this.manager.getSize(),
          Bukkit.getCurrentTick())) {
        this.doTick();
      }
      // 在假人所属区域线程上驱动其动作, 避免跨区域线程操作实体
      actionManager.tick(bukkitPlayer);
    }
  }

  private void cancel() {
    var task = this.task;
    if (task != null) {
      task.cancel();
    }
  }

  /**
   * 处理第一次 tick
   *
   * <p>在这里在 {@link NMSServerPlayer#doTick()} 之后, 强行设置一次坐标解决被其他插件干预导致随机传送
   *
   * <p>似乎是 clearfog 或者 multiverse 插件导致的
   */
  private void doFirstTick() {
    var handle = this.player.getHandle();
    var player = this.player.getPlayer();
    var x = handle.getX();
    var y = handle.getY();
    var z = handle.getZ();

    // 将本 tick 的移动取消
    handle.setXo(x);
    handle.setYo(y);
    handle.setZo(z);

    handle.doTick();

    // clearFog 插件会在第一次传送的时候改变了玩家的位置, 因此必须进行一次传送
    // Folia 下使用异步传送, 完成后回到实体所属区域线程同步 NMS 坐标
    var location = player.getLocation();
    float yaw = location.getYaw();
    float pitch = location.getPitch();
    player
        .teleportAsync(new Location(location.getWorld(), x, y, z, yaw, pitch))
        .whenComplete(
            (success, error) -> {
              // 传送被拒绝或异常时保留 firstTick, 下个 tick 重试修正坐标
              if (error != null || !Boolean.TRUE.equals(success)) {
                return;
              }
              Schedulers.entity(
                  Main.getInstance(),
                  player,
                  () -> {
                    if (this.firstTick) {
                      handle.absMoveTo(x, y, z, yaw, pitch);
                      this.firstTick = false;
                    }
                  });
            });
  }

  private void doTick() {
    var handle = this.player.getHandle();
    handle.doTick();
  }
}
