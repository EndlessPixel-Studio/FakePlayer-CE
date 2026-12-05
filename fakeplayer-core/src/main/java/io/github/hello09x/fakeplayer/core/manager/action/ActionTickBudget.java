package io.github.hello09x.fakeplayer.core.manager.action;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntSupplier;
import org.jetbrains.annotations.NotNull;

/**
 * 每 tick 的动作执行预算: 预算用尽后动作顺延到下一个 tick, 避免大量 interval=1 的动作占满主线程。
 *
 * <p>Folia 下各区域线程会并发调用 {@link #tryAcquire()}, 用单变量原子 CAS 保证计数一致, 不再抢占全局锁。
 */
public class ActionTickBudget {

  /** 高 32 位是当前 tick, 低 32 位是本 tick 已执行数; 一次 CAS 即可完成「跨 tick 重置 + 计数」 */
  private final AtomicLong state = new AtomicLong(Long.MIN_VALUE);

  private final IntSupplier tickSupplier;

  /** limit 小于等于 0 表示不限制 */
  private volatile int limit = Integer.MAX_VALUE;

  public ActionTickBudget(@NotNull IntSupplier tickSupplier) {
    this.tickSupplier = tickSupplier;
  }

  public void setLimit(int limit) {
    this.limit = limit <= 0 ? Integer.MAX_VALUE : limit;
  }

  /** 尝试获取本 tick 的一个执行名额 */
  public boolean tryAcquire() {
    var tick = tickSupplier.getAsInt();
    while (true) {
      var current = state.get();
      if (tick != (current >>> 32)) {
        if (state.compareAndSet(current, (long) tick << 32)) {
          continue;
        }
        continue;
      }
      if ((int) current >= limit) {
        return false;
      }
      if (state.compareAndSet(current, current + 1)) {
        return true;
      }
    }
  }
}
