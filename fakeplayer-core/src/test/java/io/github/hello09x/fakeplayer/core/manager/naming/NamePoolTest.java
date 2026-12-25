package io.github.hello09x.fakeplayer.core.manager.naming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class NamePoolTest {

  @Test
  void builtInNamesAreValidMinecraftNamesAcrossLanguagesAndTiers() {
    var entries = NamePool.builtInEntries();
    assertFalse(entries.isEmpty());
    var seen = new HashSet<String>();
    var combos = new HashSet<String>();
    for (var entry : entries) {
      var name = entry.name();
      assertTrue(name.matches("[a-z0-9_]{3,16}"), "invalid built-in name: " + name);
      assertTrue(seen.add(name), "duplicate built-in name: " + name);
      combos.add(entry.language() + ":" + entry.tier());
    }
    for (var language : NamePool.Language.values()) {
      for (var tier : NamePool.Tier.values()) {
        assertTrue(
            combos.contains(language + ":" + tier), "missing pool: " + language + "/" + tier);
      }
    }
  }

  @Test
  void chineseRatioControlsLanguageSelection() {
    var english =
        new NamePool(
            List.of(new NamePool.Entry("alex", NamePool.Language.ENGLISH, NamePool.Tier.COMMON)),
            0.0,
            1,
            1,
            1);
    var random = new Random(42);
    for (int i = 0; i < 100; i++) {
      assertEquals("alex", english.next(random));
    }

    var chinese =
        new NamePool(
            List.of(
                new NamePool.Entry("xiaoming", NamePool.Language.CHINESE, NamePool.Tier.COMMON)),
            1.0,
            1,
            1,
            1);
    for (int i = 0; i < 100; i++) {
      assertEquals("xiaoming", chinese.next(random));
    }

    var fallback =
        new NamePool(
            List.of(new NamePool.Entry("alex", NamePool.Language.ENGLISH, NamePool.Tier.COMMON)),
            1.0,
            1,
            1,
            1);
    assertEquals("alex", fallback.next(random));
  }

  @Test
  void tierWeightsMakeCommonNamesMoreFrequent() {
    var entries =
        List.of(
            new NamePool.Entry("common", NamePool.Language.ENGLISH, NamePool.Tier.COMMON),
            new NamePool.Entry("normal", NamePool.Language.ENGLISH, NamePool.Tier.NORMAL),
            new NamePool.Entry("rare", NamePool.Language.ENGLISH, NamePool.Tier.RARE));
    var pool = new NamePool(entries, 0.0, 3, 2, 1);
    var random = new Random(12345);
    var counts = new EnumMap<NamePool.Tier, Integer>(NamePool.Tier.class);
    for (var tier : NamePool.Tier.values()) {
      counts.put(tier, 0);
    }
    var sample = 6000;
    for (int i = 0; i < sample; i++) {
      var picked = pool.next(random);
      assertNotNull(picked);
      var tier =
          entries.stream()
              .filter(entry -> entry.name().equals(picked))
              .findFirst()
              .orElseThrow()
              .tier();
      counts.put(tier, counts.get(tier) + 1);
    }
    assertTrue(counts.get(NamePool.Tier.COMMON) > counts.get(NamePool.Tier.NORMAL));
    assertTrue(counts.get(NamePool.Tier.NORMAL) > counts.get(NamePool.Tier.RARE));
    assertTrue(Math.abs(counts.get(NamePool.Tier.COMMON) - sample * 3 / 6) <= 250);
    assertTrue(Math.abs(counts.get(NamePool.Tier.NORMAL) - sample * 2 / 6) <= 250);
    assertTrue(Math.abs(counts.get(NamePool.Tier.RARE) - sample * 1 / 6) <= 250);
  }

  @Test
  void fallsBackWhenPreferredLanguageHasZeroWeight() {
    var pool =
        new NamePool(
            List.of(
                new NamePool.Entry("xiaoming", NamePool.Language.CHINESE, NamePool.Tier.COMMON),
                new NamePool.Entry("alex", NamePool.Language.ENGLISH, NamePool.Tier.RARE)),
            1.0,
            0,
            0,
            1);
    for (int i = 0; i < 20; i++) {
      assertEquals("alex", pool.next(new Random(i)));
    }
  }

  @Test
  void zeroWeightsReturnNullInsteadOfThrowing() {
    var pool =
        new NamePool(
            List.of(new NamePool.Entry("alex", NamePool.Language.ENGLISH, NamePool.Tier.COMMON)),
            0.0,
            0,
            0,
            0);
    assertNull(pool.next(new Random(1)));
  }
}
