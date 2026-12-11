package io.github.hello09x.fakeplayer.core.util.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ReleaseCacheTest {

  private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

  private static final class MutableClock extends Clock {
    private Instant now = START;

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return this.now;
    }

    void advance(Duration amount) {
      this.now = this.now.plus(amount);
    }
  }

  @Test
  void returnsSameReleaseWithinTtlWithoutReloading() throws IOException {
    var clock = new MutableClock();
    var cache = new ReleaseCache(clock, Duration.ofMinutes(5));
    var loads = new AtomicInteger();
    var release = new Release();
    release.setTagName("fp.build1");

    var first =
        cache.get(
            "key",
            () -> {
              loads.incrementAndGet();
              return release;
            });
    clock.advance(Duration.ofMinutes(4));
    var second =
        cache.get(
            "key",
            () -> {
              loads.incrementAndGet();
              return release;
            });

    assertSame(first, second);
    assertEquals(1, loads.get());
  }

  @Test
  void reloadsAfterTtlExpires() throws IOException {
    var clock = new MutableClock();
    var cache = new ReleaseCache(clock, Duration.ofMinutes(5));
    var loads = new AtomicInteger();

    cache.get(
        "key",
        () -> {
          loads.incrementAndGet();
          var r = new Release();
          r.setTagName("fp.build" + loads.get());
          return r;
        });
    clock.advance(Duration.ofMinutes(6));
    var after =
        cache.get(
            "key",
            () -> {
              loads.incrementAndGet();
              var r = new Release();
              r.setTagName("fp.build" + loads.get());
              return r;
            });

    assertEquals(2, loads.get());
    assertEquals("fp.build2", after.getTagName());
  }

  @Test
  void invalidateForcesNextLoad() throws IOException {
    var clock = new MutableClock();
    var cache = new ReleaseCache(clock, Duration.ofMinutes(5));
    var loads = new AtomicInteger();

    cache.get(
        "key",
        () -> {
          loads.incrementAndGet();
          return new Release();
        });
    cache.invalidate("key");
    cache.get(
        "key",
        () -> {
          loads.incrementAndGet();
          return new Release();
        });

    assertEquals(2, loads.get());
  }

  @Test
  void differentKeysDoNotShareCache() throws IOException {
    var clock = new MutableClock();
    var cache = new ReleaseCache(clock, Duration.ofMinutes(5));
    var loads = new AtomicInteger();

    cache.get(
        "a",
        () -> {
          loads.incrementAndGet();
          return new Release();
        });
    cache.get(
        "b",
        () -> {
          loads.incrementAndGet();
          return new Release();
        });

    assertEquals(2, loads.get());
  }
}
