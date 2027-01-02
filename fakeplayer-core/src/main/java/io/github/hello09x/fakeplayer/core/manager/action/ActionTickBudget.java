package io.github.hello09x.fakeplayer.core.manager.action;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntSupplier;
import org.jetbrains.annotations.NotNull;

/**
 * 每 tick 的动作执行预算: 预算用尽后动作顺延到下一个 tick, 避免大量 interval=1 的动作占满主线程。
 *
 * <p>Folia 下各区域线程会并发调用 {@link #tryAcquire()}; 同一 tick 内使用 CAS 计数, 仅在 tick 切换时短暂进入同步块重置计数。
 */
public class ActionTickBudget {

  private final IntSupplier tickSupplier;

  private final AtomicInteger used = new AtomicInteger();
  private final AtomicLong deferredTotal = new AtomicLong();

  private volatile int limit = Integer.MAX_VALUE;

  /** 由同步块写入, 仅在 tick 切换时变化 */
  private volatile int currentTick = Integer.MIN_VALUE;

  public ActionTickBudget(@NotNull IntSupplier tickSupplier) {
    this.tickSupplier = tickSupplier;
  }

  /** limit 小于等于 0 表示不限制; 只在配置重载时调用, 不需要加锁 */
  public void setLimit(int limit) {
    var normalized = limit <= 0 ? Integer.MAX_VALUE : limit;
    if (this.limit != normalized) {
      this.limit = normalized;
    }
  }

  /** 因本 tick 预算用尽而顺延的累计次数 */
  public long deferredTotal() {
    return this.deferredTotal.get();
  }

  /** 当前 tick 已使用的执行名额 */
  public int used() {
    return this.used.get();
  }

  /** 当前每 tick 执行上限；Integer.MAX_VALUE 表示不限制 */
  public int limit() {
    return this.limit == Integer.MAX_VALUE ? 0 : this.limit;
  }

  /** 尝试获取本 tick 的一个执行名额 */
  public boolean tryAcquire() {
    var tick = tickSupplier.getAsInt();
    for (; ; ) {
      var known = this.currentTick;
      if (tick < known) {
        // 迟到的旧 tick 调用不能重置新 tick 的计数
        return false;
      }
      if (known != tick) {
        synchronized (this) {
          if (tick < this.currentTick) {
            return false;
          }
          if (this.currentTick != tick) {
            // 先清零再发布新 tick, 让看到新 tick 的线程同步看到已清零的计数
            this.used.set(0);
            this.currentTick = tick;
          }
        }
        continue;
      }

      var current = this.used.get();
      if (current >= this.limit) {
        this.deferredTotal.incrementAndGet();
        return false;
      }
      if (this.used.compareAndSet(current, current + 1)) {
        return true;
      }
    }
  }
}
