package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.api.platform.PlatformScheduler;
import io.github.hello09x.fakeplayer.api.platform.ServerPlatform;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScriptLifecycleAndFilesRegressionTest {

  @TempDir Path tempDir;

  private Object previousMain;
  private Main main;
  private Path scriptsDir;

  @BeforeEach
  void setUp() throws Exception {
    main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("ScriptLifecycleAndFilesRegressionTest"));
    when(main.getDataFolder()).thenReturn(tempDir.toFile());
    when(main.isEnabled()).thenReturn(true);
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    previousMain = field.get(null);
    field.set(null, main);
    scriptsDir = tempDir.resolve("script");
    Files.createDirectories(scriptsDir);
  }

  @AfterEach
  void tearDown() throws Exception {
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    field.set(null, previousMain);
  }

  private static void writeScript(Path dir, String fileName, String body) throws Exception {
    Files.writeString(dir.resolve(fileName), body);
  }

  @Test
  void notifySenderFlagControlsRuntimePolicyAndDispatchErrors() throws Exception {
    try (var bukkit = mockStatic(Bukkit.class);
        var platforms = mockStatic(Platforms.class);
        var lang = mockStatic(LangUtils.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.dispatchCommand(any(CommandSender.class), anyString())).thenReturn(false);

      var platform = mock(ServerPlatform.class);
      when(platform.isSpigot()).thenReturn(true);
      platforms.when(Platforms::current).thenReturn(platform);
      var scheduler = mock(PlatformScheduler.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);

      var pendingGlobalRunnables = new ArrayList<Runnable>();
      when(scheduler.runGlobalLater(any(), eq(20L), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                pendingGlobalRunnables.add(inv.getArgument(2));
                return mock(TaskHandle.class);
              });

      var sender = mock(CommandSender.class);
      var scriptConfig = mock(ScriptConfig.class);

      // 1) sleep 后策略变为拒绝: notifySender=false 时不发消息, 不执行命令
      writeScript(scriptsDir, "runtime.fpfunction", "sleep 20\nsay hello\n");
      var policyAfterSleep = mock(ScriptCommandPolicy.class);
      when(policyAfterSleep.isScriptLineAllowed(anyString())).thenReturn(true);
      when(policyAfterSleep.isScriptLineAllowed(any(), anyString())).thenReturn(false);
      when(scriptConfig.getPolicy()).thenReturn(policyAfterSleep);

      var manager = new ScriptManager(scriptConfig);
      try {
        var result = manager.run(sender, "runtime", false);
        assertEquals(ScriptManager.RunStatus.STARTED, result.status());
        assertEquals(1, pendingGlobalRunnables.size());
        pendingGlobalRunnables.get(0).run();
        verify(server, never()).dispatchCommand(any(CommandSender.class), anyString());
        lang.verifyNoInteractions();

        // notifySender=true 时同样的运行时拒绝应当发送提示
        pendingGlobalRunnables.clear();
        writeScript(scriptsDir, "runtime2.fpfunction", "sleep 20\nsay hello\n");
        var policyNotify = mock(ScriptCommandPolicy.class);
        when(policyNotify.isScriptLineAllowed(anyString())).thenReturn(true);
        when(policyNotify.isScriptLineAllowed(any(), anyString())).thenReturn(false);
        when(scriptConfig.getPolicy()).thenReturn(policyNotify);
        manager.run(sender, "runtime2", true);
        pendingGlobalRunnables.get(0).run();
        lang.verify(() -> LangUtils.send(eq(sender), any()), times(1));
        lang.clearInvocations();

        // 2) 命令分发返回 false: notifySender=false 时不发 dispatch 错误, true 时发送
        writeScript(scriptsDir, "fail.fpfunction", "say boom\n");
        var allowPolicy = mock(ScriptCommandPolicy.class);
        when(allowPolicy.isScriptLineAllowed(anyString())).thenReturn(true);
        when(allowPolicy.isScriptLineAllowed(any(), anyString())).thenReturn(true);
        when(scriptConfig.getPolicy()).thenReturn(allowPolicy);
        manager.run(sender, "fail", false);
        verify(server, times(1)).dispatchCommand(sender, "say boom");
        lang.verifyNoInteractions();

        manager.run(sender, "fail", true);
        verify(server, times(2)).dispatchCommand(sender, "say boom");
        lang.verify(() -> LangUtils.send(eq(sender), any()), times(1));
      } finally {
        manager.shutdown();
      }
    }
  }

  @Test
  void playerSleepUsesEntitySchedulerAndStopsWhenOfflineOrEntityRemoved() throws Exception {
    try (var bukkit = mockStatic(Bukkit.class);
        var platforms = mockStatic(Platforms.class);
        var lang = mockStatic(LangUtils.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.dispatchCommand(any(CommandSender.class), anyString())).thenReturn(true);
      bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);

      var platform = mock(ServerPlatform.class);
      when(platform.isSpigot()).thenReturn(true);
      platforms.when(Platforms::current).thenReturn(platform);
      var scheduler = mock(PlatformScheduler.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);

      var entityRunnables = new ArrayList<Runnable>();
      var entityHandle = mock(TaskHandle.class);
      var player = mock(Player.class);
      when(player.isOnline()).thenReturn(true);
      when(scheduler.runEntityLater(any(), any(Player.class), eq(10L), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                entityRunnables.add(inv.getArgument(3));
                return entityHandle;
              });

      writeScript(scriptsDir, "p.fpfunction", "sleep 10\nsay later\n");
      var policy = mock(ScriptCommandPolicy.class);
      when(policy.isScriptLineAllowed(anyString())).thenReturn(true);
      when(policy.isScriptLineAllowed(any(), anyString())).thenReturn(true);
      var scriptConfig = mock(ScriptConfig.class);
      when(scriptConfig.getPolicy()).thenReturn(policy);

      var manager = new ScriptManager(scriptConfig);
      try {
        manager.run(player, "p");
        verify(scheduler, never()).runGlobalLater(any(), anyLong(), any(Runnable.class));
        assertEquals(1, entityRunnables.size());

        // 玩家下线后即使延迟任务触发也不再执行
        assertEquals(1, activeScriptCount(manager));
        when(player.isOnline()).thenReturn(false);
        entityRunnables.remove(0).run();
        verify(server, never()).dispatchCommand(any(CommandSender.class), anyString());
        assertEquals(0, activeScriptCount(manager));

        // 实体已被移除导致 entityLater 返回 null 时不报错且终止脚本，并且不能泄漏活跃计数
        when(player.isOnline()).thenReturn(true);
        when(scheduler.runEntityLater(any(), any(Player.class), eq(10L), any(Runnable.class)))
            .thenReturn(null);
        assertDoesNotThrow(() -> manager.run(player, "p"));
        verify(server, never()).dispatchCommand(any(CommandSender.class), anyString());
        assertEquals(0, activeScriptCount(manager));
      } finally {
        manager.shutdown();
      }
    }
  }

  @Test
  void playerCommandHopsToOwnerThreadOnceAndAvoidsCrossThreadDispatch() throws Exception {
    try (var bukkit = mockStatic(Bukkit.class);
        var platforms = mockStatic(Platforms.class);
        var lang = mockStatic(LangUtils.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.dispatchCommand(any(CommandSender.class), anyString())).thenReturn(true);

      var platform = mock(ServerPlatform.class);
      when(platform.isSpigot()).thenReturn(false);
      platforms.when(Platforms::current).thenReturn(platform);
      var scheduler = mock(PlatformScheduler.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);

      var entityRunnables = new ArrayList<Runnable>();
      when(scheduler.runEntity(any(), any(Player.class), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                entityRunnables.add(inv.getArgument(2));
                return mock(TaskHandle.class);
              });

      var player = mock(Player.class);
      when(player.isOnline()).thenReturn(true);

      writeScript(scriptsDir, "hop.fpfunction", "say hop\n");
      var policy = mock(ScriptCommandPolicy.class);
      when(policy.isScriptLineAllowed(anyString())).thenReturn(true);
      when(policy.isScriptLineAllowed(any(), anyString())).thenReturn(true);
      var scriptConfig = mock(ScriptConfig.class);
      when(scriptConfig.getPolicy()).thenReturn(policy);
      var manager = new ScriptManager(scriptConfig);
      try {
        // 首次不在玩家所属线程 -> 投递到实体线程后才执行命令
        bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(false, true);
        manager.run(player, "hop");
        verify(server, never()).dispatchCommand(any(CommandSender.class), anyString());
        assertEquals(1, entityRunnables.size());
        entityRunnables.remove(0).run();
        verify(server, times(1)).dispatchCommand(player, "say hop");

        // 始终不在所属线程时最多只跳一次, 不会无限重投递也不会跨线程执行
        entityRunnables.clear();
        bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(player)).thenReturn(false);
        manager.run(player, "hop");
        assertEquals(1, entityRunnables.size());
        entityRunnables.remove(0).run();
        assertEquals(0, entityRunnables.size());
        verify(server, times(1)).dispatchCommand(player, "say hop");
      } finally {
        manager.shutdown();
      }
    }
  }

  @Test
  void shutdownCancelsTrackedSleepHandlesAndBlocksLateOrNewScripts() throws Exception {
    try (var bukkit = mockStatic(Bukkit.class);
        var platforms = mockStatic(Platforms.class);
        var lang = mockStatic(LangUtils.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.dispatchCommand(any(CommandSender.class), anyString())).thenReturn(true);

      var platform = mock(ServerPlatform.class);
      when(platform.isSpigot()).thenReturn(true);
      platforms.when(Platforms::current).thenReturn(platform);
      var scheduler = mock(PlatformScheduler.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);

      var globalRunnables = new ArrayList<Runnable>();
      var handles = new ArrayList<TaskHandle>();
      when(scheduler.runGlobalLater(any(), eq(50L), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                globalRunnables.add(inv.getArgument(2));
                var handle = mock(TaskHandle.class);
                handles.add(handle);
                return handle;
              });

      writeScript(scriptsDir, "slow.fpfunction", "sleep 50\nsay should-not-run\n");
      var policy = mock(ScriptCommandPolicy.class);
      when(policy.isScriptLineAllowed(anyString())).thenReturn(true);
      when(policy.isScriptLineAllowed(any(), anyString())).thenReturn(true);
      var scriptConfig = mock(ScriptConfig.class);
      when(scriptConfig.getPolicy()).thenReturn(policy);

      var sender = mock(CommandSender.class);
      var manager = new ScriptManager(scriptConfig);
      manager.run(sender, "slow", false);
      assertEquals(1, handles.size());

      manager.shutdown();
      manager.shutdown();
      verify(handles.get(0), times(1)).cancel();

      // 模拟调度器未真正取消（例如禁用后才触发）, 任务体自身也会拒绝执行
      globalRunnables.get(0).run();
      verify(server, never()).dispatchCommand(any(CommandSender.class), anyString());

      // shutdown 后再触发 run 也不会执行命令
      assertDoesNotThrow(() -> manager.run(sender, "slow", false));
      verify(server, never()).dispatchCommand(any(CommandSender.class), anyString());

      // 未显式调用 shutdown 但插件 isEnabled 已变 false 时同样拦截
      var manager2 = new ScriptManager(scriptConfig);
      try {
        when(main.isEnabled()).thenReturn(false);
        manager2.run(sender, "slow", false);
        globalRunnables.get(globalRunnables.size() - 1).run();
        verify(server, never()).dispatchCommand(any(CommandSender.class), anyString());
      } finally {
        manager2.shutdown();
      }
    }
  }

  @Test
  void scriptFilesResolveRoundTripsMixedCaseExtensionsAndListedNames() throws Exception {
    var upper = write(scriptsDir, "Night.FPFUNCTION", "fp list");
    var lower = write(scriptsDir, "day.fpfunction", "fp list");
    write(scriptsDir, "readme.txt", "ignore");

    var listed = ScriptFiles.list(scriptsDir);
    assertEquals(List.of("day", "Night"), listed);
    for (var name : listed) {
      assertNotNull(ScriptFiles.resolve(scriptsDir, name), name);
    }

    // 文件名主体小写 + 扩展名大写输入, 也能命中磁盘上的小写扩展名文件
    assertEquals(lower, ScriptFiles.resolve(scriptsDir, "day.FPFUNCTION"));
    assertEquals(upper, ScriptFiles.resolve(scriptsDir, "Night.FPFUNCTION"));
    assertEquals(lower, ScriptFiles.resolve(scriptsDir, "  DAY  "));
    assertNull(ScriptFiles.resolve(scriptsDir, "../day"));
    assertNull(ScriptFiles.resolve(scriptsDir, "sub/day"));

    // 符号链接不被视为脚本文件
    try {
      Files.createSymbolicLink(scriptsDir.resolve("link.fpfunction"), lower);
      assertNull(ScriptFiles.resolve(scriptsDir, "link"));
      assertEquals(List.of("day", "Night"), ScriptFiles.list(scriptsDir));
    } catch (UnsupportedOperationException | java.io.IOException ignored) {
      // 文件系统不支持符号链接时跳过该断言
    }

    try (var bukkit = mockStatic(Bukkit.class);
        var platforms = mockStatic(Platforms.class);
        var lang = mockStatic(LangUtils.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.dispatchCommand(any(CommandSender.class), anyString())).thenReturn(true);
      var platform = mock(ServerPlatform.class);
      when(platform.isSpigot()).thenReturn(true);
      platforms.when(Platforms::current).thenReturn(platform);
      platforms.when(Platforms::scheduler).thenReturn(mock(PlatformScheduler.class));

      var policy = mock(ScriptCommandPolicy.class);
      when(policy.isScriptLineAllowed(anyString())).thenReturn(true);
      when(policy.isScriptLineAllowed(any(), anyString())).thenReturn(true);
      var scriptConfig = mock(ScriptConfig.class);
      when(scriptConfig.getPolicy()).thenReturn(policy);
      var manager = new ScriptManager(scriptConfig);
      try {
        var result = manager.run(mock(CommandSender.class), "Night", false);
        assertEquals(ScriptManager.RunStatus.STARTED, result.status());
        assertEquals("Night", result.name());
      } finally {
        manager.shutdown();
      }
    }
  }

  @Test
  void groupScopedBlacklistChecksRuntimeSenderAfterParsePrecheck() throws Exception {
    try (var bukkit = mockStatic(Bukkit.class);
        var lang = mockStatic(LangUtils.class)) {
      var server = mock(Server.class);
      bukkit.when(Bukkit::getServer).thenReturn(server);
      when(server.dispatchCommand(any(CommandSender.class), anyString())).thenReturn(true);

      writeScript(scriptsDir, "scoped.fpfunction", "fp cmd Bot_1 say secret\n");
      var blacklist =
          new FpCmdBlacklist(
              "group.",
              List.of(),
              List.of(),
              List.of(),
              List.of(
                  new FpCmdBlacklist.CommandBan(
                      "*", List.of("say secret"), List.of("vip"), List.of())));
      var policy =
          new ScriptCommandPolicy(true, true, java.util.Map.of(), java.util.Map.of(), blacklist);
      var scriptConfig = mock(ScriptConfig.class);
      when(scriptConfig.getPolicy()).thenReturn(policy);

      var vipSender = mock(CommandSender.class);
      when(vipSender.hasPermission("group.vip")).thenReturn(true);
      var guestSender = mock(CommandSender.class);

      var manager = new ScriptManager(scriptConfig);
      try {
        assertEquals(
            ScriptManager.RunStatus.STARTED, manager.run(vipSender, "scoped", false).status());
        verify(server, never()).dispatchCommand(eq(vipSender), anyString());

        assertEquals(
            ScriptManager.RunStatus.STARTED, manager.run(guestSender, "scoped", false).status());
        verify(server, times(1)).dispatchCommand(guestSender, "fp cmd Bot_1 say secret");
      } finally {
        manager.shutdown();
      }
    }
  }

  private static Path write(Path dir, String name, String content) throws Exception {
    return Files.writeString(dir.resolve(name), content);
  }

  private static int activeScriptCount(ScriptManager manager) throws Exception {
    Field field = ScriptManager.class.getDeclaredField("activeScripts");
    field.setAccessible(true);
    return ((Map<?, ?>) field.get(manager)).size();
  }
}
