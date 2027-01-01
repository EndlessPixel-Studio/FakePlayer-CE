package io.github.endlesspixel.fakeplayer.core.manager;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.Provider;
import io.github.endlesspixel.fakeplayer.core.autoschedule.AutoSchedulePlanner;
import io.github.endlesspixel.fakeplayer.core.autoschedule.AutoScheduleProfile;
import io.github.endlesspixel.fakeplayer.core.autoschedule.AutoScheduleScene;
import io.github.endlesspixel.fakeplayer.core.http.HttpEventManager;
import io.github.hello09x.fakeplayer.api.platform.PlatformScheduler;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AutoScheduleAndTpsLimitRegressionTest {

  private Object previousMain;
  private Main main;

  @BeforeEach
  void setUp() throws Exception {
    main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("AutoScheduleAndTpsLimitRegressionTest"));
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    previousMain = field.get(null);
    field.set(null, main);
  }

  @AfterEach
  void tearDown() throws Exception {
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    field.set(null, previousMain);
  }

  @Test
  void overnightWindowWeekdaysBelongToStartDay() {
    var scene =
        new AutoScheduleScene(
            "monday-night",
            "pro",
            LocalTime.of(22, 0),
            LocalTime.of(6, 0),
            EnumSet.of(DayOfWeek.MONDAY),
            0,
            -1,
            -1D,
            -1D);

    assertTrue(scene.matches(LocalTime.of(23, 30), DayOfWeek.MONDAY, 0, 20D));
    assertTrue(scene.matches(LocalTime.of(2, 0), DayOfWeek.TUESDAY, 0, 20D));
    assertFalse(scene.matches(LocalTime.of(6, 0), DayOfWeek.TUESDAY, 0, 20D));
    assertFalse(scene.matches(LocalTime.of(2, 0), DayOfWeek.MONDAY, 0, 20D));
    assertFalse(scene.matches(LocalTime.of(23, 30), DayOfWeek.TUESDAY, 0, 20D));
    assertFalse(scene.matches(LocalTime.of(23, 0), DayOfWeek.TUESDAY, 0, 20D));

    var nonOvernight =
        new AutoScheduleScene(
            "monday-evening",
            "pro",
            LocalTime.of(18, 0),
            LocalTime.of(23, 0),
            EnumSet.of(DayOfWeek.MONDAY),
            0,
            -1,
            -1D,
            -1D);
    assertTrue(nonOvernight.matches(LocalTime.of(20, 0), DayOfWeek.MONDAY, 0, 20D));
    assertFalse(nonOvernight.matches(LocalTime.of(20, 0), DayOfWeek.TUESDAY, 0, 20D));
  }

  @Test
  void nonFiniteTpsNeverBypassesConfiguredTpsBounds() {
    var minScene = new AutoScheduleScene("min", "pro", null, null, Set.of(), 0, -1, 18D, -1D);
    assertFalse(minScene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 0, Double.NaN));
    assertFalse(minScene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 0, Double.POSITIVE_INFINITY));
    assertFalse(minScene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 0, 17.9D));
    assertTrue(minScene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 0, 19D));

    var maxScene = new AutoScheduleScene("max", "pro", null, null, Set.of(), 0, -1, -1D, 19.5D);
    assertFalse(maxScene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 0, Double.NaN));
    assertFalse(maxScene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 0, 19.6D));
    assertTrue(maxScene.matches(LocalTime.NOON, DayOfWeek.MONDAY, 0, 19D));

    var unconstrained = new AutoScheduleScene("any", "pro", null, null, Set.of(), 0, -1, -1D, -1D);
    assertTrue(unconstrained.matches(LocalTime.NOON, DayOfWeek.MONDAY, 0, Double.NaN));
  }

  @Test
  void tpsLimiterSkipsInvalidTpsSamplesWithoutReducingOrScheduling() {
    try (var bukkit = mockStatic(Bukkit.class);
        var platforms = mockStatic(Platforms.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      var scheduler = mock(PlatformScheduler.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);

      var config = mock(FakeplayerConfig.class);
      when(config.getTpsAdaptiveThreshold()).thenReturn(18D);
      when(config.getTpsAdaptiveMinCount()).thenReturn(1);
      when(config.getMaxSpawnLimit()).thenReturn(10);
      when(config.getPlayerLimit()).thenReturn(10);

      var limiter =
          new TpsAdaptiveLimitManager(config, mockProvider(mock(FakeplayerManager.class)));
      try {
        when(server.getTPS()).thenReturn(new double[0]);
        limiter.check();
        when(server.getTPS()).thenReturn(null);
        limiter.check();
        when(server.getTPS()).thenReturn(new double[] {Double.NaN});
        limiter.check();
        when(server.getTPS()).thenReturn(new double[] {Double.POSITIVE_INFINITY});
        limiter.check();

        assertEquals(0, limiter.getReduction());
        platforms.verifyNoInteractions();
      } finally {
        limiter.shutdown();
      }
    }
  }

  @Test
  void tpsLimiterExemptsOpsFromRemovalAndRecoveryMessages() {
    try (var bukkit = mockStatic(Bukkit.class);
        var platforms = mockStatic(Platforms.class);
        var lang = mockStatic(LangUtils.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.getTPS()).thenReturn(new double[] {12D});

      var scheduler = mock(PlatformScheduler.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);
      when(scheduler.runGlobal(any(), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                inv.getArgument(1, Runnable.class).run();
                return mock(TaskHandle.class);
              });

      var op = mock(Player.class);
      when(op.getName()).thenReturn("OpAdmin");
      when(op.isOp()).thenReturn(true);
      var regular = mock(Player.class);
      when(regular.getName()).thenReturn("Steve");
      when(regular.isOp()).thenReturn(false);
      bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(op, regular));

      var opFakes = List.of(namedFake("OpFake1"), namedFake("OpFake2"), namedFake("OpFake3"));
      var regularFakes = List.of(namedFake("Fake1"), namedFake("Fake2"), namedFake("Fake3"));
      var mgr = mock(FakeplayerManager.class);
      when(mgr.isFake(any(Player.class))).thenReturn(false);
      when(mgr.getAll(op)).thenReturn(opFakes);
      when(mgr.getAll(regular)).thenReturn(regularFakes);

      var config = mock(FakeplayerConfig.class);
      when(config.getTpsAdaptiveThreshold()).thenReturn(18D);
      when(config.getTpsAdaptiveMinCount()).thenReturn(1);
      when(config.getMaxSpawnLimit()).thenReturn(10);
      when(config.getPlayerLimit()).thenReturn(3);
      when(config.getSpawnLimit(any())).thenReturn(3);

      var limiter = new TpsAdaptiveLimitManager(config, mockProvider(mgr));
      try {
        limiter.check();

        assertEquals(1, limiter.getReduction());
        verify(mgr, never()).getAll(op);
        verify(mgr, times(1)).getAll(regular);
        verify(mgr, times(1)).remove(eq("Fake3"), anyString());
        verify(mgr, never()).remove(eq("OpFake1"), anyString());
        verify(mgr, never()).remove(eq("OpFake2"), anyString());
        verify(mgr, never()).remove(eq("OpFake3"), anyString());
        lang.verify(() -> LangUtils.send(eq(op), any()), never());

        // 再降一轮: 上限从 3 -> 2 -> 1, 把 Fake2 也移除
        limiter.check();
        assertEquals(2, limiter.getReduction());
        verify(mgr, times(1)).remove(eq("Fake2"), anyString());
        verify(mgr, never()).getAll(op);

        // TPS 恢复后回到 1, 正常恢复通知不发给 OP
        when(server.getTPS()).thenReturn(new double[] {20D});
        limiter.check();
        assertEquals(1, limiter.getReduction());
        lang.verify(() -> LangUtils.send(eq(op), any()), never());
      } finally {
        limiter.shutdown();
      }
    }
  }

  @Test
  void tpsLimiterReloadAfterShutdownIsSafeAndRepeatedReloadKeepsSingleTask() {
    var config = mock(FakeplayerConfig.class);
    when(config.isTpsAdaptiveEnabled()).thenReturn(true);
    when(config.getTpsAdaptiveInterval()).thenReturn(3600);

    var limiter = new TpsAdaptiveLimitManager(config, mockProvider(mock(FakeplayerManager.class)));
    assertDoesNotThrow(limiter::start);
    assertDoesNotThrow(limiter::reload);
    assertDoesNotThrow(limiter::reload);
    assertDoesNotThrow(limiter::shutdown);
    assertDoesNotThrow(limiter::reload);
    assertDoesNotThrow(limiter::start);
    assertDoesNotThrow(limiter::shutdown);
    assertEquals(0, limiter.getReduction());
  }

  @Test
  void autoScheduleSanitizesTpsAndCachesAvailableScenes() {
    try (var bukkit = mockStatic(Bukkit.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of());

      var profile = new AutoScheduleProfile("balanced", 3, 0D, 10);
      var planner = new AutoSchedulePlanner(Map.of("balanced", profile), Map.of(), "balanced");
      var config = mock(FakeplayerConfig.class);
      when(config.getAutoSchedulePlanner()).thenReturn(planner);
      when(config.getAutoScheduleScene()).thenReturn("auto");
      when(config.getServerLimit()).thenReturn(100);
      when(config.getAutoScheduleInterval()).thenReturn(30);
      when(config.getAutoScheduleBatchSize()).thenReturn(2);
      when(config.isTpsAdaptiveEnabled()).thenReturn(false);
      when(config.isAutoScheduleEnabled()).thenReturn(false);

      var scenes1 = new LinkedHashMap<String, AutoScheduleScene>();
      scenes1.put("peak", scene("peak"));
      when(config.getAutoScheduleScenes()).thenReturn(scenes1);

      var mgr = mock(FakeplayerManager.class);
      when(mgr.getAll(any(io.github.hello09x.fakeplayer.core.util.OfflineCreator.class)))
          .thenReturn(List.of());
      when(mgr.getSize()).thenReturn(0);

      var tpsLimiter = mock(TpsAdaptiveLimitManager.class);
      var clock = Clock.fixed(Instant.parse("2026-01-05T12:00:00Z"), ZoneOffset.UTC);
      var auto = new AutoScheduleManager(config, mockProvider(mgr), tpsLimiter, clock);

      when(server.getTPS()).thenReturn(null);
      assertEquals(20D, auto.status().tps());
      when(server.getTPS()).thenReturn(new double[0]);
      assertEquals(20D, auto.status().tps());
      when(server.getTPS()).thenReturn(new double[] {Double.NaN});
      assertEquals(20D, auto.status().tps());
      when(server.getTPS()).thenReturn(new double[] {16.5D});
      assertEquals(16.5D, auto.status().tps());

      var first = auto.availableScenes();
      assertEquals(List.of("auto", "peak"), first);
      assertSame(first, auto.availableScenes());

      var scenes2 = new LinkedHashMap<String, AutoScheduleScene>();
      scenes2.put("quiet", scene("quiet"));
      when(config.getAutoScheduleScenes()).thenReturn(scenes2);
      assertEquals(List.of("auto", "quiet"), auto.availableScenes());
    }
  }

  @Test
  void autoSchedulePublishesSceneSwitchOncePerChange() {
    try (var bukkit = mockStatic(Bukkit.class);
        var schedulers = mockStatic(Schedulers.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of());
      when(server.getTPS()).thenReturn(new double[] {19.5D});
      schedulers
          .when(() -> Schedulers.global(any(), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                inv.getArgument(1, Runnable.class).run();
                return mock(TaskHandle.class);
              });

      var profile = new AutoScheduleProfile("balanced", 0, 0D, 0);
      var planner =
          new AutoSchedulePlanner(
              Map.of("balanced", profile),
              Map.of("peak", scene("peak"), "quiet", scene("quiet")),
              "balanced");
      var config = mock(FakeplayerConfig.class);
      when(config.getAutoSchedulePlanner()).thenReturn(planner);
      when(config.getAutoScheduleScene()).thenReturn("auto");
      when(config.isAutoScheduleEnabled()).thenReturn(true);
      when(config.getAutoScheduleInterval()).thenReturn(30);
      when(config.getAutoScheduleBatchSize()).thenReturn(0);
      when(config.getServerLimit()).thenReturn(100);
      when(config.isTpsAdaptiveEnabled()).thenReturn(false);
      when(config.getTpsAdaptiveMinCount()).thenReturn(0);
      when(config.getAutoScheduleScenes())
          .thenReturn(new LinkedHashMap<>(Map.of("peak", scene("peak"), "quiet", scene("quiet"))));

      var mgr = mock(FakeplayerManager.class);
      when(mgr.getAll(any(io.github.hello09x.fakeplayer.core.util.OfflineCreator.class)))
          .thenReturn(List.of());
      when(mgr.getSize()).thenReturn(0);
      var tpsLimiter = mock(TpsAdaptiveLimitManager.class);
      var events = mock(HttpEventManager.class);
      var clock = Clock.fixed(Instant.parse("2026-01-05T12:00:00Z"), ZoneOffset.UTC);
      var auto = new AutoScheduleManager(config, mockProvider(mgr), tpsLimiter, clock, events);

      assertTrue(auto.setScene("peak"));
      verify(events).publishSchedule("peak", "peak", "balanced", 0, 19.5D);
      auto.trigger();
      verify(events, times(1)).publishSchedule("peak", "peak", "balanced", 0, 19.5D);

      assertTrue(auto.setScene("quiet"));
      verify(events).publishSchedule("quiet", "quiet", "balanced", 0, 19.5D);
    }
  }

  private static AutoScheduleScene scene(String name) {
    return new AutoScheduleScene(name, "balanced", null, null, Set.of(), 0, -1, -1D, -1D);
  }

  private static Player namedFake(String name) {
    var fake = mock(Player.class);
    when(fake.getName()).thenReturn(name);
    return fake;
  }

  @SuppressWarnings("unchecked")
  private static <T> Provider<T> mockProvider(T instance) {
    var provider = (Provider<T>) mock(Provider.class);
    when(provider.get()).thenReturn(instance);
    return provider;
  }
}
