package io.github.hello09x.fakeplayer.core.entity;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 每 tick 假人实体运算 (NMS {@code ServerPlayer#doTick}) 的全局分片预算 (#198)。
 *
 * <p>假人数量超过预算时, 按创建序号 + 当前 tick 把假人分成 {@code ceil(总数 / 上限)} 片, 每 tick 只让其中一片执行 {@code doTick},
 * 其余假人顺延到之后的 tick。动作的 tick 不受影响, 仍由 {@code action-per-tick-limit} 约束。
 */
public final class FakeplayerTickBudget {

  private static final AtomicLong SEQUENCE = new AtomicLong();

  private FakeplayerTickBudget() {}

  /** 为新建的假人分配一个只增不减的序号, 用于分片 */
  public static long nextOrdinal() {
    return SEQUENCE.getAndIncrement();
  }

  /**
   * @param limit 每 tick 最多执行 doTick 的假人数, 小于等于 0 表示不限制
   * @param ordinal 假人的创建序号
   * @param total 当前假人总数
   * @param tick 当前服务器 tick
   * @return 本 tick 是否执行 doTick
   */
  public static boolean shouldTick(long limit, long ordinal, int total, int tick) {
    if (limit <= 0 || total <= limit) {
      return true;
    }
    var stride = ((long) total + limit - 1) / limit;
    return Math.floorMod(ordinal + tick, stride) == 0;
  }
}
