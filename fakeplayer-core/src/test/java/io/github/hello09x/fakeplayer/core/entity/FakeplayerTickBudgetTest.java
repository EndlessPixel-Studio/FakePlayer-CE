package io.github.hello09x.fakeplayer.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FakeplayerTickBudgetTest {

  @Test
  void nonPositiveLimitMeansUnlimited() {
    for (var ordinal = 0; ordinal < 100; ordinal++) {
      assertTrue(FakeplayerTickBudget.shouldTick(0, ordinal, 500, 1));
      assertTrue(FakeplayerTickBudget.shouldTick(-1, ordinal, 500, 1));
    }
  }

  @Test
  void totalWithinLimitMeansUnlimited() {
    for (var ordinal = 0; ordinal < 10; ordinal++) {
      assertTrue(FakeplayerTickBudget.shouldTick(10, ordinal, 10, 1));
    }
  }

  @Test
  void eachSliceRunsOncePerStride() {
    // 总数 10, 上限 4 -> stride = 3, 每 tick 执行约 3~4 个假人, 每个假人每 3 tick 执行一次
    var total = 10;
    var limit = 4;
    var executed = 0;
    for (var ordinal = 0; ordinal < total; ordinal++) {
      var ticks = 0;
      for (var tick = 0; tick < 3; tick++) {
        if (FakeplayerTickBudget.shouldTick(limit, ordinal, total, tick)) {
          ticks++;
          executed++;
        }
      }
      assertEquals(1, ticks, "ordinal " + ordinal);
    }
    assertEquals(total, executed);
  }

  @Test
  void neverExceedsLimitPlusOne() {
    var total = 100;
    var limit = 30;
    var executed = 0;
    for (var ordinal = 0; ordinal < total; ordinal++) {
      if (FakeplayerTickBudget.shouldTick(limit, ordinal, total, 5)) {
        executed++;
      }
    }
    assertTrue(executed <= limit + 1, "executed " + executed);
    assertTrue(executed > 0);
  }
}
