package io.github.hello09x.fakeplayer.core.manager.action;

import java.util.function.IntSupplier;
import org.jetbrains.annotations.NotNull;

/**
 * 每 tick 的动作执行预算: 预算用尽后动作顺延到下一个 tick, 避免大量 interval=1 的动作占满主线程。
 *
 * <p>Folia 下各区域线程会并发调用 {@link #tryAcquire()}, 用同一把锁保证计数一致。
 */
public class ActionTickBudget {

  private final IntSupplier tickSupplier;

  private int limit = Integer.MAX_VALUE;

  private int currentTick = Integer.MIN_VALUE;

  private int used;

  public ActionTickBudget(@NotNull IntSupplier tickSupplier) {
    this.tickSupplier = tickSupplier;
  }

  /** limit 小于等于 0 表示不限制 */
  public void setLimit(int limit) {
    synchronized (this) {
      this.limit = limit <= 0 ? Integer.MAX_VALUE : limit;
    }
  }

  /** 尝试获取本 tick 的一个执行名额 */
  public boolean tryAcquire() {
    synchronized (this) {
      var tick = tickSupplier.getAsInt();
      if (tick != currentTick) {
        currentTick = tick;
        used = 0;
      }
      if (used >= limit) {
        return false;
      }
      used++;
      return true;
    }
  }
}
