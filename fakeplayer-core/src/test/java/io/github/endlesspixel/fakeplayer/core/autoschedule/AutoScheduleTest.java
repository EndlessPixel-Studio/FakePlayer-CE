package io.github.endlesspixel.fakeplayer.core.autoschedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AutoScheduleTest {

  @Test
  void profileTargetAddsPerPlayerWithCap() {
    var profile = new AutoScheduleProfile("balanced", 5, 1D, 30);
    assertEquals(5, profile.target(0));
    assertEquals(15, profile.target(10));
    assertEquals(30, profile.target(100));
  }

  @Test
  void profileFractionalPerPlayerIsFloored() {
    var profile = new AutoScheduleProfile("half", 0, 0.5D, 0);
    assertEquals(0, profile.target(1));
    assertEquals(1, profile.target(2));
    assertEquals(1, profile.target(3));
    assertEquals(2, profile.target(4));
  }

  @Test
  void profileSanitizesNegativeValues() {
    var profile = new AutoScheduleProfile("bad", -5, -1D, -3);
    assertEquals(0, profile.target(10));
  }

  @Test
  void sceneMatchesTimeRangeIncludingOvernight() {
    var day =
        new AutoScheduleScene(
            "peak", "pro", LocalTime.of(18, 0), LocalTime.of(23, 0), Set.of(), 0, -1, -1D, -1D);
    assertFalse(day.matches(LocalTime.of(17, 59), DayOfWeek.MONDAY, 1, 20D));
    assertTrue(day.matches(LocalTime.of(18, 0), DayOfWeek.MONDAY, 1, 20D));
    assertTrue(day.matches(LocalTime.of(22, 59), DayOfWeek.MONDAY, 1, 20D));
    assertFalse(day.matches(LocalTime.of(23, 0), DayOfWeek.MONDAY, 1, 20D));

    var night =
        new AutoScheduleScene(
            "night", "lowcost", LocalTime.of(22, 0), LocalTime.of(6, 0), Set.of(), 0, -1, -1D, -1D);
    assertTrue(night.matches(LocalTime.of(23, 30), DayOfWeek.MONDAY, 0, 20D));
    assertTrue(night.matches(LocalTime.of(5, 59), DayOfWeek.MONDAY, 0, 20D));
    assertFalse(night.matches(LocalTime.of(6, 0), DayOfWeek.MONDAY, 0, 20D));
    assertFalse(night.matches(LocalTime.of(12, 0), DayOfWeek.MONDAY, 0, 20D));
  }

  @Test
  void sceneMatchesWeekdays() {
    var scene =
        new AutoScheduleScene(
            "friday", "pro", null, null, EnumSet.of(DayOfWeek.FRIDAY), 0, -1, -1D, -1D);
    assertTrue(scene.matches(LocalTime.NOON, DayOfWeek.FRIDAY, 0, 20D));
    assertFalse(scene.matches(LocalTime.NOON, DayOfWeek.SATURDAY, 0, 20D));
  }

  @Test
  void sceneMatchesOnlineAndTpsRanges() {
    var scene = new AutoScheduleScene("busy", "pro", null, null, Set.of(), 5, 10, 18D, 19.5D);
    assertFalse(scene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 4, 19D));
    assertTrue(scene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 5, 18D));
    assertTrue(scene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 10, 19.5D));
    assertFalse(scene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 11, 19D));
    assertFalse(scene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 5, 17.9D));
    assertFalse(scene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 5, 19.6D));

    var empty = new AutoScheduleScene("empty", "lowcost", null, null, Set.of(), 0, 0, -1D, -1D);
    assertTrue(empty.matches(LocalTime.NOON, DayOfWeek.MONDAY, 0, 20D));
    assertFalse(empty.matches(LocalTime.NOON, DayOfWeek.MONDAY, 1, 20D));
  }

  @Test
  void applyCapsRespectsServerSlotsAndTpsReduction() {
    assertEquals(15, AutoSchedulePlanner.applyCaps(15, 20, 0, 1));
    assertEquals(7, AutoSchedulePlanner.applyCaps(15, 7, 0, 1));
    assertEquals(0, AutoSchedulePlanner.applyCaps(15, -2, 0, 1));
    assertEquals(3, AutoSchedulePlanner.applyCaps(7, 20, 4, 1));
    assertEquals(2, AutoSchedulePlanner.applyCaps(15, 20, 100, 2));
    // TPS 降额不能把低于 min-count 的目标抬高
    assertEquals(1, AutoSchedulePlanner.applyCaps(1, 20, 10, 5));
  }

  @Test
  void plannerPicksFirstMatchingScene() {
    var profiles = profiles();
    var scenes = new LinkedHashMap<String, AutoScheduleScene>();
    scenes.put(
        "quiet",
        new AutoScheduleScene(
            "quiet", "lowcost", LocalTime.of(0, 0), LocalTime.of(8, 0), Set.of(), 0, -1, -1D, -1D));
    scenes.put(
        "peak",
        new AutoScheduleScene(
            "peak", "pro", LocalTime.of(18, 0), LocalTime.of(23, 0), Set.of(), 1, -1, 18D, -1D));
    scenes.put(
        "promo",
        new AutoScheduleScene("promo", "balanced", null, null, Set.of(), 20, -1, -1D, -1D));
    var planner = new AutoSchedulePlanner(profiles, scenes, "balanced");

    var quiet = planner.resolve("auto", LocalTime.of(3, 0), DayOfWeek.MONDAY, 25, 20D);
    assertEquals("quiet", quiet.scene());
    assertEquals("lowcost", quiet.profile().name());

    var peak = planner.resolve("auto", LocalTime.of(20, 0), DayOfWeek.MONDAY, 25, 20D);
    assertEquals("peak", peak.scene());
    assertEquals("pro", peak.profile().name());

    var promo = planner.resolve("auto", LocalTime.of(14, 0), DayOfWeek.MONDAY, 25, 20D);
    assertEquals("promo", promo.scene());
    assertEquals("balanced", promo.profile().name());

    var fallback = planner.resolve("auto", LocalTime.of(14, 0), DayOfWeek.MONDAY, 2, 20D);
    assertEquals(AutoSchedulePlanner.DEFAULT_SCENE, fallback.scene());
    assertEquals("balanced", fallback.profile().name());
  }

  @Test
  void plannerManualSceneOverridesConditions() {
    var scenes = new LinkedHashMap<String, AutoScheduleScene>();
    scenes.put(
        "peak",
        new AutoScheduleScene(
            "peak", "pro", LocalTime.of(18, 0), LocalTime.of(23, 0), Set.of(), 1, -1, 18D, -1D));
    var planner = new AutoSchedulePlanner(profiles(), scenes, "balanced");
    var manual = planner.resolve("PEAK", LocalTime.of(3, 0), DayOfWeek.MONDAY, 0, 5D);
    assertEquals("peak", manual.scene());
    assertEquals("pro", manual.profile().name());

    var missing = planner.resolve("missing", LocalTime.of(3, 0), DayOfWeek.MONDAY, 0, 5D);
    assertEquals(AutoSchedulePlanner.DEFAULT_SCENE, missing.scene());
    assertEquals("balanced", missing.profile().name());
    assertTrue(planner.hasScene("Peak"));
    assertFalse(planner.hasScene("missing"));
  }

  @Test
  void plannerFallsBackToFirstProfileWhenDefaultMissing() {
    var profiles = new LinkedHashMap<String, AutoScheduleProfile>();
    profiles.put("only", new AutoScheduleProfile("only", 3, 0D, 0));
    var planner = new AutoSchedulePlanner(profiles, Map.of(), "missing");
    var plan = planner.resolve("auto", LocalTime.NOON, DayOfWeek.MONDAY, 0, 20D);
    assertEquals("only", plan.profile().name());
  }

  @Test
  void plannerReturnsNullProfileWhenNoProfilesConfigured() {
    var planner = new AutoSchedulePlanner(Map.of(), Map.of(), "balanced");
    var plan = planner.resolve("auto", LocalTime.NOON, DayOfWeek.MONDAY, 0, 20D);
    assertEquals(AutoSchedulePlanner.DEFAULT_SCENE, plan.scene());
    assertNull(plan.profile());
  }

  private static Map<String, AutoScheduleProfile> profiles() {
    var profiles = new LinkedHashMap<String, AutoScheduleProfile>();
    profiles.put("lowcost", new AutoScheduleProfile("lowcost", 2, 0D, 10));
    profiles.put("balanced", new AutoScheduleProfile("balanced", 5, 1D, 30));
    profiles.put("pro", new AutoScheduleProfile("pro", 10, 2D, 60));
    return profiles;
  }
}
