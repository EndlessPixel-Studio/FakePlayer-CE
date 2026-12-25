package io.github.hello09x.fakeplayer.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class StandCacheTest {

  @Test
  void cachesWithinTtlAndExpires() {
    var now = new AtomicLong(1000);
    var cache = new StandCache<String>(10_000L, 8, now::get);

    cache.put("a");
    now.set(10_999);
    assertTrue(cache.contains("a"));
    now.set(11_000);
    assertFalse(cache.contains("a"));
    assertEquals(0, cache.size());
  }

  @Test
  void fullCacheEvictsExpiredEntriesWithoutDroppingFreshOnes() {
    var now = new AtomicLong(1000);
    var cache = new StandCache<String>(10_000L, 3, now::get);

    cache.put("expired-1");
    cache.put("expired-2");
    now.set(20_000);
    cache.put("fresh-1");
    cache.put("fresh-2");

    // 写入时容量已满, 应只淘汰过期的两条, 保留仍有效的 fresh-1
    assertTrue(cache.contains("fresh-1"));
    assertTrue(cache.contains("fresh-2"));
    assertFalse(cache.contains("expired-1"));
  }

  @Test
  void fullCacheOfFreshEntriesClearsToMakeRoom() {
    var now = new AtomicLong(1000);
    var cache = new StandCache<String>(10_000L, 2, now::get);

    cache.put("a");
    cache.put("b");
    cache.put("c");

    assertTrue(cache.contains("c"));
    assertEquals(1, cache.size());
  }
}
