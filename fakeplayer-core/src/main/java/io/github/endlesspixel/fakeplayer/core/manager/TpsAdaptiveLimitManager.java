package io.github.endlesspixel.fakeplayer.core.manager;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.GOLD;
import static net.kyori.adventure.text.format.NamedTextColor.GREEN;
import static net.kyori.adventure.text.format.NamedTextColor.RED;

import com.google.inject.Inject;
import com.google.inject.Provider;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * 根据最近一分钟的平均 TPS 动态调整每位玩家的假人上限。
 *
 * <p>参考 xiplugin/FakePlayerPlus 的同名功能：TPS 低于阈值时每隔一个周期把上限降 1，并移除创建者名下最新召唤的超额假人；TPS 恢复后每周期降价
 * 1，直到回到配置的上限。减少量只影响「该玩家上限」，不修改配置文件。
 */
@Singleton
public class TpsAdaptiveLimitManager {

  private static final Logger log = Main.getInstance().getLogger();

  private final FakeplayerConfig config;
  private final Provider<FakeplayerManager> manager;
  private final ScheduledExecutorService executor;

  private volatile int reduction = 0;
  private boolean stopped = false;
  private ScheduledFuture<?> task;

  @Inject
  public TpsAdaptiveLimitManager(
      @NotNull FakeplayerConfig config, @NotNull Provider<FakeplayerManager> manager) {
    this.config = config;
    this.manager = manager;
    ThreadFactory factory =
        runnable -> {
          var thread = new Thread(runnable, "fakeplayer-tps-limit");
          thread.setDaemon(true);
          return thread;
        };
    this.executor = Executors.newSingleThreadScheduledExecutor(factory);
  }

  /** 启动定时器；配置未启用时不注册任何任务 */
  public synchronized void start() {
    if (this.stopped) {
      return;
    }
    this.reschedule();
  }

  /** 配置重载后按新参数重新注册定时器 */
  public synchronized void reload() {
    this.reduction = 0;
    this.reschedule();
  }

  /** 插件停用时停止定时器并恢复上限 */
  public synchronized void shutdown() {
    this.reduction = 0;
    this.stopped = true;
    if (this.task != null) {
      this.task.cancel(false);
      this.task = null;
    }
    this.executor.shutdownNow();
  }

  /** 当前从每位玩家上限中扣减的数量 */
  public int getReduction() {
    return this.reduction;
  }

  /** 扣除动态减少量后的全局上限 */
  public int effectiveLimit() {
    return Math.max(
        this.config.getTpsAdaptiveMinCount(), this.config.getPlayerLimit() - this.reduction);
  }

  /** 该玩家实际的上限: 按权限覆盖后再扣减 TPS */
  public int effectiveLimit(@NotNull CommandSender sender) {
    return Math.max(
        this.config.getTpsAdaptiveMinCount(), this.config.getSpawnLimit(sender) - this.reduction);
  }

  private void reschedule() {
    if (this.task != null) {
      this.task.cancel(false);
      this.task = null;
    }
    if (this.stopped || this.executor.isShutdown() || !this.config.isTpsAdaptiveEnabled()) {
      return;
    }
    var interval = Math.max(1, this.config.getTpsAdaptiveInterval());
    this.task =
        this.executor.scheduleWithFixedDelay(
            this::checkSafely, interval, interval, TimeUnit.SECONDS);
  }

  private void checkSafely() {
    try {
      this.check();
    } catch (Throwable e) {
      // 定时任务里抛异常会让它永久停止, 后续再也不检查 TPS
      log.warning("TPS adaptive limit check failed: " + e);
    }
  }

  void check() {
    var tpsArray = Bukkit.getServer().getTPS();
    // 空数组或 NaN/Infinity 样本不可用于判断: 跳过本轮, 避免误降上限或抛 AIOOBE 中断检查
    if (tpsArray == null || tpsArray.length == 0 || !Double.isFinite(tpsArray[0])) {
      return;
    }
    var tps = tpsArray[0];
    if (tps >= this.config.getTpsAdaptiveThreshold()) {
      synchronized (this) {
        if (this.stopped || this.reduction <= 0) {
          return;
        }
        this.reduction--;
      }
      if (Bukkit.getOnlinePlayers().isEmpty()) {
        return;
      }
      var tpsText = text(String.valueOf(tps), GOLD);
      Schedulers.global(
          Main.getInstance(),
          () -> {
            var mgr = this.manager.get();
            for (Player player : Bukkit.getOnlinePlayers()) {
              if (player.isOp() || mgr.isFake(player)) {
                continue;
              }
              LangUtils.send(
                  player,
                  translatable(
                          "fakeplayer.tps-adaptive.limit-recovered",
                          tpsText,
                          text(this.effectiveLimit(player), GOLD))
                      .color(GREEN));
            }
          });
      return;
    }

    synchronized (this) {
      if (this.stopped) {
        return;
      }
      var maxReduction =
          Math.max(
              0L, (long) this.config.getMaxSpawnLimit() - this.config.getTpsAdaptiveMinCount());
      if (this.reduction >= maxReduction) {
        return;
      }
      this.reduction++;
    }
    if (Bukkit.getOnlinePlayers().isEmpty()) {
      return;
    }
    var tpsText = text(String.valueOf(tps), GOLD);

    Schedulers.global(
        Main.getInstance(),
        () -> {
          var mgr = this.manager.get();
          for (Player player : Bukkit.getOnlinePlayers()) {
            // OP 不受上限约束 (与 FakeplayerManager.checkLimit 一致), 也不应被 TPS 自适应清理假人
            if (player.isOp() || mgr.isFake(player)) {
              continue;
            }
            var limit = this.effectiveLimit(player);
            LangUtils.send(
                player,
                translatable("fakeplayer.tps-adaptive.limit-decreased", tpsText, text(limit, GOLD))
                    .color(RED));
            List<Player> fakes = mgr.getAll(player);
            for (var i = fakes.size() - 1; i >= limit && i >= 0; i--) {
              var fake = fakes.get(i);
              if (fake != null) {
                mgr.remove(fake.getName(), "TPS adaptive limit");
              }
            }
          }
        });
  }
}
