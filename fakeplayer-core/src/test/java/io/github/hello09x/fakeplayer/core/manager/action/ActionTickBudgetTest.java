package io.github.hello09x.fakeplayer.core.manager.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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

  @Test
  void concurrentAcquireNeverExceedsLimit() throws Exception {
    var tick = new AtomicInteger(1);
    var budget = new ActionTickBudget(tick::get);
    budget.setLimit(50);

    int threads = 8;
    int attemptsPerThread = 2000;
    var acquired = new AtomicInteger();
    var start = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(threads)) {
      for (int i = 0; i < threads; i++) {
        pool.submit(
            () -> {
              try {
                start.await();
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
              }
              for (int j = 0; j < attemptsPerThread; j++) {
                if (budget.tryAcquire()) {
                  acquired.incrementAndGet();
                }
              }
            });
      }
      start.countDown();
      pool.shutdown();
      assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
    }

    assertEquals(50, acquired.get());
    assertFalse(budget.tryAcquire());
  }
}
