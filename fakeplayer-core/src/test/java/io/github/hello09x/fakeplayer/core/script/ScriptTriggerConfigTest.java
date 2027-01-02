package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScriptTriggerConfigTest {

  @TempDir Path tempDir;
  private Object previousMain;

  @BeforeEach
  void setUp() throws Exception {
    var main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("ScriptTriggerConfigTest"));
    when(main.getDataFolder()).thenReturn(tempDir.toFile());
    when(main.getResource("script.yml"))
        .thenAnswer(inv -> getClass().getResourceAsStream("/script.yml"));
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
  void parsesScheduleAndEventTriggersAndSkipsInvalidEntries() throws Exception {
    Files.writeString(
        tempDir.resolve("script.yml"),
        """
        version: 4
        fp-cmd-enabled: true
        script-allow-fp-cmd: false
        triggers:
          timezone: "Asia/Shanghai"
          entries:
            morning:
              script: broadcast
              cron: "0 8 * * *"
              cooldown: 10s
            patrol:
              script: patrol
              interval: 30m
              allow-overlap: true
              max-concurrent: 3
            deathhook:
              script: death-hook
              event: death
              fakeplayer: "Bot_*"
              creator: "Admin?"
              world: world
              message: died
              cooldown: 500ms
            lowtps:
              script: low-tps
              event: tps
              tps-below: 12.5
            scene:
              script: scene-hook
              event: schedule
              scene: "night_*"
            bad-both:
              script: x
              cron: "0 0 * * *"
              interval: 1m
            bad-event:
              script: x
              event: unknown
            bad-cron:
              script: x
              cron: "61 * * * *"
            missing-script:
              interval: 1m
            bad-duration:
              script: x
              interval: soon
        """);

    var config = new ScriptConfig();
    var triggers = config.getTriggers();
    assertEquals(5, triggers.size());

    var morning = triggers.get(0);
    assertEquals("morning", morning.name());
    assertEquals("broadcast", morning.script());
    assertEquals("0 8 * * *", morning.cron());
    assertNull(morning.interval());
    assertNull(morning.event());
    assertEquals(Duration.ofSeconds(10), morning.cooldown());
    assertEquals("Asia/Shanghai", morning.timezone().getId());
    assertFalse(morning.allowOverlap());
    assertEquals(1, morning.maxConcurrent());

    var patrol = triggers.get(1);
    assertEquals(Duration.ofMinutes(30), patrol.interval());
    assertTrue(patrol.allowOverlap());
    assertEquals(3, patrol.maxConcurrent());

    var death = triggers.get(2);
    assertEquals("death", death.event());
    assertEquals("Bot_*", death.fakeplayerPattern());
    assertEquals("Admin?", death.creatorPattern());
    assertEquals("world", death.world());
    assertEquals("died", death.messageKeyword());
    assertEquals(Duration.ofMillis(500), death.cooldown());

    var lowTps = triggers.get(3);
    assertEquals("tps", lowTps.event());
    assertEquals(12.5, lowTps.tpsBelow());

    var scene = triggers.get(4);
    assertEquals("schedule", scene.event());
    assertEquals("night_*", scene.scenePattern());
  }

  @Test
  void templateContainsEmptyTriggersSectionAndVersionFour() throws Exception {
    var file = tempDir.resolve("script.yml");
    Files.writeString(file, "version: 3\nfp-cmd-enabled: true\nscript-allow-fp-cmd: false\n");
    var config = new ScriptConfig();
    assertEquals(4, config.getVersion());
    assertTrue(config.getTriggers().isEmpty());
    var upgraded = Files.readString(file);
    assertTrue(upgraded.contains("triggers:"));
    assertTrue(upgraded.contains("version: 4"));
    assertNotNull(config.getPolicy());
  }
}
