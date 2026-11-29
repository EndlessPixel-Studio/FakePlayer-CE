package io.github.hello09x.fakeplayer.core.manager.action;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ActionTickBudgetTest {

  @Test
  void acquireFailsAfterLimitInSameTick() {
    var tick = new AtomicInteger(1);
    var budget = new ActionTickBudget(tick::get);
    budget.setLimit(2);

    assertTrue(budget.tryAcquire());
    assertTrue(budget.tryAcquire());
    assertFalse(budget.tryAcquire());
  }

  @Test
  void budgetResetsOnNextTick() {
    var tick = new AtomicInteger(1);
    var budget = new ActionTickBudget(tick::get);
    budget.setLimit(2);

    assertTrue(budget.tryAcquire());
    assertTrue(budget.tryAcquire());
    assertFalse(budget.tryAcquire());

    tick.set(2);
    assertTrue(budget.tryAcquire());
    assertTrue(budget.tryAcquire());
    assertFalse(budget.tryAcquire());
  }

  @Test
  void nonPositiveLimitMeansUnlimited() {
    var budget = new ActionTickBudget(() -> 1);
    budget.setLimit(0);
    for (var i = 0; i < 1000; i++) {
      assertTrue(budget.tryAcquire());
    }
  }

  @Test
  void limitCanBeChangedAtRuntime() {
    var budget = new ActionTickBudget(() -> 1);
    budget.setLimit(1);
    assertTrue(budget.tryAcquire());
    assertFalse(budget.tryAcquire());

    // reload 后调大上限, 同一 tick 内立即生效
    budget.setLimit(3);
    assertTrue(budget.tryAcquire());
    assertTrue(budget.tryAcquire());
    assertFalse(budget.tryAcquire());
  }
}
