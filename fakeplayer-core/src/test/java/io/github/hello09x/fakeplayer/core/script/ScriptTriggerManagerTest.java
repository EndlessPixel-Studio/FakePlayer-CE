package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.Provider;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.ConsoleCommandSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ScriptTriggerManagerTest {

  private Object previousMain;
  private Main main;
  private MutableClock clock;
  private ScriptManager scriptManager;
  private ScriptConfig scriptConfig;
  private ConsoleCommandSender console;

  @BeforeEach
  void setUp() throws Exception {
    main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("ScriptTriggerManagerTest"));
    when(main.isEnabled()).thenReturn(true);
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    previousMain = field.get(null);
    field.set(null, main);
    clock = new MutableClock(Instant.parse("2027-01-02T00:00:00Z"));
    scriptManager = mock(ScriptManager.class);
    scriptConfig = mock(ScriptConfig.class);
    when(scriptConfig.getTriggers()).thenReturn(List.of());
    console = mock(ConsoleCommandSender.class);
  }

  @AfterEach
  void tearDown() throws Exception {
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    field.set(null, previousMain);
  }

  @SuppressWarnings("unchecked")
  private Provider<FakeplayerManager> managerProvider() {
    var manager = mock(FakeplayerManager.class);
    Provider<FakeplayerManager> provider = mock(Provider.class);
    when(provider.get()).thenReturn(manager);
    return provider;
  }

  private static ScriptTrigger trigger(
      String name,
      String script,
      String cron,
      Duration interval,
      String event,
      Duration cooldown,
      boolean allowOverlap,
      int maxConcurrent) {
    return new ScriptTrigger(
        name,
        script,
        cron,
        interval,
        event,
        null,
        null,
        null,
        null,
        null,
        null,
        ZoneOffset.UTC,
        cooldown,
        allowOverlap,
        maxConcurrent);
  }

  @Test
  void filtersWorldFakeplayerCreatorMessageSceneAndTps() {
    var trigger =
        new ScriptTrigger(
            "t",
            "s",
            null,
            null,
            "death",
            "world",
            "Bot_*",
            "Admin?",
            "died",
            null,
            "night_*",
            ZoneOffset.UTC,
            Duration.ZERO,
            false,
            1);
    assertTrue(
        ScriptTriggerManager.matchesFilters(
            trigger,
            Map.of(
                "world", "world",
                "name", "Bot_1",
                "owner", "Admin7",
                "message", "Bot_1 DIED",
                "scene", "night_1")));
    assertFalse(
        ScriptTriggerManager.matchesFilters(
            trigger,
            Map.of("world", "nether", "name", "Bot_1", "owner", "Admin7", "message", "died")));
    assertFalse(
        ScriptTriggerManager.matchesFilters(
            trigger,
            Map.of("world", "world", "name", "Human", "owner", "Admin7", "message", "died")));
    assertFalse(
        ScriptTriggerManager.matchesFilters(
            trigger,
            Map.of("world", "world", "name", "Bot_1", "owner", "Visitor", "message", "died")));
    assertFalse(
        ScriptTriggerManager.matchesFilters(
            trigger,
            Map.of("world", "world", "name", "Bot_1", "owner", "Admin7", "message", "fell")));
    assertFalse(
        ScriptTriggerManager.matchesFilters(
            trigger,
            Map.of(
                "world", "world", "name", "Bot_1", "owner", "Admin7", "message", "died", "scene",
                "day")));

    var tpsTrigger =
        new ScriptTrigger(
            "tps",
            "s",
            null,
            null,
            "tps",
            null,
            null,
            null,
            null,
            15.0,
            null,
            ZoneOffset.UTC,
            Duration.ZERO,
            false,
            1);
    assertTrue(ScriptTriggerManager.matchesFilters(tpsTrigger, Map.of("tps", 10.0)));
    assertFalse(ScriptTriggerManager.matchesFilters(tpsTrigger, Map.of("tps", 15.0)));
    assertFalse(ScriptTriggerManager.matchesFilters(tpsTrigger, Map.of()));
  }

  @Test
  void globMatchingIsCaseInsensitiveAndLiteralSafe() {
    assertTrue(ScriptTriggerManager.globMatches("Bot_*", "bot_alpha"));
    assertTrue(ScriptTriggerManager.globMatches("Admin?", "ADMIN7"));
    assertFalse(ScriptTriggerManager.globMatches("Admin?", "Admin77"));
    assertTrue(ScriptTriggerManager.globMatches("Bot(1)", "bot(1)"));
    assertFalse(ScriptTriggerManager.globMatches("Bot(1)", "Bot1"));
  }

  @Test
  void intervalTriggerRunsAndReschedulesWithoutCatchUpBurst() {
    when(scriptConfig.getTriggers())
        .thenReturn(
            List.of(
                trigger(
                    "patrol",
                    "patrol",
                    null,
                    Duration.ofSeconds(30),
                    null,
                    Duration.ZERO,
                    false,
                    1)));
    when(scriptManager.runAutomated(any(), eq("patrol"), anyInt(), eq(false)))
        .thenReturn(
            new ScriptManager.RunResult(ScriptManager.RunStatus.STARTED, "patrol", null, null));

    try (var schedulers = mockStatic(Schedulers.class);
        var bukkit = mockStatic(Bukkit.class)) {
      schedulers
          .when(() -> Schedulers.globalTimer(eq(main), eq(20L), eq(20L), any(Runnable.class)))
          .thenReturn(mock(TaskHandle.class));
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.getConsoleSender()).thenReturn(console);

      var manager = new ScriptTriggerManager(scriptConfig, scriptManager, managerProvider(), clock);
      manager.start();
      manager.tick();
      verify(scriptManager, never()).runAutomated(any(), anyString(), anyInt(), eq(false));

      clock.advance(Duration.ofSeconds(29));
      manager.tick();
      verify(scriptManager, never()).runAutomated(any(), anyString(), anyInt(), eq(false));

      clock.advance(Duration.ofSeconds(1));
      manager.tick();
      verify(scriptManager, times(1)).runAutomated(console, "patrol", 1, false);

      manager.tick();
      verify(scriptManager, times(1)).runAutomated(console, "patrol", 1, false);

      // A long stall should only schedule the next run, not replay a burst of missed intervals.
      clock.advance(Duration.ofHours(5));
      manager.tick();
      verify(scriptManager, times(2)).runAutomated(console, "patrol", 1, false);
      manager.tick();
      verify(scriptManager, times(2)).runAutomated(console, "patrol", 1, false);
      manager.shutdown();
    }
  }

  @Test
  void cooldownSkipsRapidEvents() {
    when(scriptConfig.getTriggers())
        .thenReturn(
            List.of(
                trigger(
                    "chat", "chat-hook", null, null, "chat", Duration.ofSeconds(10), false, 1)));
    when(scriptManager.runAutomated(any(), eq("chat-hook"), anyInt(), eq(false)))
        .thenReturn(
            new ScriptManager.RunResult(ScriptManager.RunStatus.STARTED, "chat-hook", null, null));

    try (var schedulers = mockStatic(Schedulers.class);
        var bukkit = mockStatic(Bukkit.class)) {
      schedulers
          .when(() -> Schedulers.global(any(), any(Runnable.class)))
          .thenAnswer(inv -> mock(TaskHandle.class));
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.getConsoleSender()).thenReturn(console);

      var manager = new ScriptTriggerManager(scriptConfig, scriptManager, managerProvider(), clock);
      manager.reload();
      // reload while not started builds states; start() is needed for handleEventNow shutdown flag
      // only
      manager.start();
      manager.handleEventNow("chat", Map.of("message", "hello"));
      manager.handleEventNow("chat", Map.of("message", "hello again"));
      verify(scriptManager, times(1)).runAutomated(console, "chat-hook", 1, false);

      clock.advance(Duration.ofSeconds(10));
      manager.handleEventNow("chat", Map.of("message", "hello"));
      verify(scriptManager, times(2)).runAutomated(console, "chat-hook", 1, false);
      manager.shutdown();
    }
  }

  @Test
  void allowOverlapPassesMaxConcurrentToScriptManager() {
    when(scriptConfig.getTriggers())
        .thenReturn(
            List.of(
                trigger("patrol", "patrol", null, Duration.ZERO, null, Duration.ZERO, true, 3)));
    when(scriptManager.runAutomated(any(), eq("patrol"), eq(3), eq(false)))
        .thenReturn(
            new ScriptManager.RunResult(ScriptManager.RunStatus.STARTED, "patrol", null, null));

    try (var schedulers = mockStatic(Schedulers.class);
        var bukkit = mockStatic(Bukkit.class)) {
      schedulers
          .when(() -> Schedulers.global(any(), any(Runnable.class)))
          .thenAnswer(inv -> mock(TaskHandle.class));
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.getConsoleSender()).thenReturn(console);
      var manager = new ScriptTriggerManager(scriptConfig, scriptManager, managerProvider(), clock);
      manager.start();
      // interval trigger needs nextRun due; manually schedule an event trigger instead
      manager.shutdown();

      var trigger =
          new ScriptTrigger(
              "chat",
              "patrol",
              null,
              null,
              "chat",
              null,
              null,
              null,
              null,
              null,
              null,
              ZoneOffset.UTC,
              Duration.ZERO,
              true,
              3);
      when(scriptConfig.getTriggers()).thenReturn(List.of(trigger));
      var manager2 =
          new ScriptTriggerManager(scriptConfig, scriptManager, managerProvider(), clock);
      manager2.start();
      manager2.handleEventNow("chat", Map.of());
      verify(scriptManager).runAutomated(console, "patrol", 3, false);
      manager2.shutdown();
    }
  }

  @Test
  void describeShowsScheduleAndLastStatus() {
    when(scriptConfig.getTriggers())
        .thenReturn(
            List.of(
                trigger(
                    "morning",
                    "broadcast",
                    "0 8 * * *",
                    null,
                    null,
                    Duration.ofSeconds(10),
                    false,
                    1)));
    var manager = new ScriptTriggerManager(scriptConfig, scriptManager, managerProvider(), clock);
    manager.reload();
    var lines = manager.describe();
    assertEquals(1, lines.size());
    assertTrue(lines.get(0).contains("morning -> broadcast"));
    assertTrue(lines.get(0).contains("cron 0 8 * * *"));
    assertTrue(lines.get(0).contains("cooldown=10s"));
    assertTrue(lines.get(0).contains("next=2027-01-02T08:00"));
    assertTrue(lines.get(0).contains("last=-"));
    assertTrue(lines.get(0).contains("status=never"));
  }

  private static final class MutableClock extends Clock {
    private Instant instant;

    private MutableClock(Instant instant) {
      this.instant = instant;
    }

    void advance(Duration duration) {
      instant = instant.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
