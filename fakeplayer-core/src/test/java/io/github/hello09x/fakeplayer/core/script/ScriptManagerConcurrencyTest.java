package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.api.platform.PlatformScheduler;
import io.github.hello09x.fakeplayer.api.platform.ServerPlatform;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScriptManagerConcurrencyTest {

  @TempDir Path tempDir;
  private Object previousMain;
  private Main main;

  @BeforeEach
  void setUp() throws Exception {
    main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("ScriptManagerConcurrencyTest"));
    when(main.getDataFolder()).thenReturn(tempDir.toFile());
    when(main.isEnabled()).thenReturn(true);
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    previousMain = field.get(null);
    field.set(null, main);
    Files.createDirectories(tempDir.resolve("script"));
  }

  @AfterEach
  void tearDown() throws Exception {
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    field.set(null, previousMain);
  }

  @Test
  void automatedRunsRespectPerScriptConcurrencyAndReleaseAfterCompletion() throws Exception {
    Files.writeString(tempDir.resolve("script/slow.fpfunction"), "sleep 100\nsay done\n");

    try (var bukkit = mockStatic(Bukkit.class);
        var platforms = mockStatic(Platforms.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.dispatchCommand(any(CommandSender.class), anyString())).thenReturn(true);
      var platform = mock(ServerPlatform.class);
      when(platform.isSpigot()).thenReturn(true);
      platforms.when(Platforms::current).thenReturn(platform);
      var scheduler = mock(PlatformScheduler.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);
      var continuations = new ArrayList<Runnable>();
      when(scheduler.runGlobalLater(any(), eq(100L), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                continuations.add(inv.getArgument(2));
                return mock(TaskHandle.class);
              });

      var policy = mock(ScriptCommandPolicy.class);
      when(policy.isScriptLineAllowed(anyString())).thenReturn(true);
      when(policy.isScriptLineAllowed(any(), anyString())).thenReturn(true);
      var config = mock(ScriptConfig.class);
      when(config.getPolicy()).thenReturn(policy);
      var manager = new ScriptManager(config);
      var sender = mock(CommandSender.class);
      try {
        assertEquals(
            ScriptManager.RunStatus.STARTED,
            manager.runAutomated(sender, "slow", 1, false).status());
        assertEquals(
            ScriptManager.RunStatus.BUSY, manager.runAutomated(sender, "slow", 1, false).status());
        assertEquals(1, continuations.size());
        continuations.get(0).run();
        // manual run is not blocked by trigger concurrency but is counted
        assertEquals(ScriptManager.RunStatus.STARTED, manager.run(sender, "slow", false).status());
        assertEquals(
            ScriptManager.RunStatus.BUSY, manager.runAutomated(sender, "slow", 1, false).status());
        assertEquals(2, continuations.size());
        continuations.get(1).run();
        assertEquals(
            ScriptManager.RunStatus.STARTED,
            manager.runAutomated(sender, "slow", 1, false).status());
      } finally {
        manager.shutdown();
      }
    }
  }
}
