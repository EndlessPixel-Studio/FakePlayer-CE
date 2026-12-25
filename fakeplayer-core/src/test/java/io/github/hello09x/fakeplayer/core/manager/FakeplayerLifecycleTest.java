package io.github.hello09x.fakeplayer.core.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.endlesspixel.fakeplayer.core.manager.AutoScheduleManager;
import io.github.endlesspixel.fakeplayer.core.manager.TpsAdaptiveLimitManager;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.economy.EconomyService;
import io.github.hello09x.fakeplayer.core.entity.Fakeplayer;
import io.github.hello09x.fakeplayer.core.manager.feature.FakeplayerFeatureManager;
import io.github.hello09x.fakeplayer.core.manager.naming.NameManager;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerSkinRepository;
import io.github.hello09x.fakeplayer.core.repository.UsedIdRepository;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@SuppressWarnings("deprecation")
class FakeplayerLifecycleTest {

  @TempDir Path tempDir;

  private Main plugin;
  private NameManager nameManager;
  private FakeplayerList playerList;
  private FakeplayerManager manager;

  @BeforeEach
  void setup() throws Exception {
    plugin = mock(Main.class);
    when(plugin.getLogger()).thenReturn(Logger.getLogger("FakeplayerLifecycleTest"));
    when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
    when(plugin.isEnabled()).thenReturn(true);
    Field pluginField = Main.class.getDeclaredField("instance");
    pluginField.setAccessible(true);
    pluginField.set(null, plugin);

    nameManager = mock(NameManager.class);
    playerList = new FakeplayerList();
    manager =
        new FakeplayerManager(
            nameManager,
            playerList,
            mock(FakeplayerFeatureManager.class),
            mock(NMSBridge.class),
            mock(FakeplayerConfig.class),
            mock(AiChatManager.class),
            mock(FakeplayerSkinRepository.class),
            mock(TpsAdaptiveLimitManager.class),
            mock(EconomyService.class),
            mock(AutoScheduleManager.class));
  }

  @Test
  void usedIdRepositoryHandlesConcurrentAddRemoveAndSaveWithoutDataLoss() throws Exception {
    var repo = new UsedIdRepository();
    var pool = Executors.newFixedThreadPool(8);
    var tasks = new ArrayList<Future<?>>();
    var ids = new ArrayList<UUID>();
    for (int i = 0; i < 200; i++) {
      ids.add(UUID.randomUUID());
    }

    for (int t = 0; t < 8; t++) {
      final int worker = t;
      tasks.add(
          pool.submit(
              () -> {
                for (int round = 0; round < 40; round++) {
                  for (var id : ids) {
                    if ((worker + round) % 2 == 0) {
                      repo.add(id);
                    } else {
                      repo.contains(id);
                      repo.exists(id);
                    }
                  }
                  if (worker % 3 == 0) {
                    repo.saveAll();
                  }
                }
                return null;
              }));
    }
    for (var f : tasks) {
      f.get(10, TimeUnit.SECONDS);
    }
    pool.shutdownNow();

    repo.saveAll();
    var reloaded = new UsedIdRepository();
    for (var id : ids) {
      assertTrue(reloaded.contains(id), "saved UUID missing after reload: " + id);
    }
    List<String> lines = Files.readAllLines(tempDir.resolve("used-uuids.txt"));
    assertFalse(lines.isEmpty());
    for (String line : lines) {
      UUID.fromString(line);
    }
  }

  @Test
  void onDisableShutsDownNameResolverAndSpawnAsyncAfterDisableFailsFuture() throws Exception {
    Field f = FakeplayerManager.class.getDeclaredField("nameResolver");
    f.setAccessible(true);
    ExecutorService resolver = (ExecutorService) f.get(manager);
    assertFalse(resolver.isShutdown());

    manager.onDisable();

    assertTrue(resolver.isShutdown(), "nameResolver must be shut down on disable");
    assertTrue(resolver.isTerminated(), "nameResolver thread must terminate on disable");

    CommandSender sender = mock(CommandSender.class);
    Location loc = mock(Location.class);
    when(loc.clone()).thenReturn(loc);
    var future = manager.spawnAsync(sender, "LateBot", loc, 1000L);
    assertNotNull(
        future, "late spawn must return a future rather than throwing RejectedExecutionException");
    var error = future.handle((v, e) -> e).get(2, TimeUnit.SECONDS);
    assertNotNull(error, "late spawn future should complete exceptionally");
  }

  @Test
  void renameOwnershipAllowsOpAndConsoleButRejectsNonOwnerNonOp() throws Exception {
    UUID uuid = UUID.randomUUID();
    Player fakePlayer = mock(Player.class);
    when(fakePlayer.getName()).thenReturn("OldBot");
    when(fakePlayer.getUniqueId()).thenReturn(uuid);

    CommandSender owner = mock(CommandSender.class);
    when(owner.getName()).thenReturn("Owner");

    Fakeplayer fake = mock(Fakeplayer.class);
    when(fake.getName()).thenReturn("OldBot");
    when(fake.getUUID()).thenReturn(uuid);
    when(fake.getPlayer()).thenReturn(fakePlayer);
    when(fake.getCreator()).thenReturn(owner);
    assertTrue(playerList.add(fake));

    var bindReached = new RuntimeException("reached-getSpecifiedName");
    when(nameManager.validateName("NewBot")).thenReturn("NewBot");
    when(nameManager.getSpecifiedName(any(CommandSender.class), eq("NewBot")))
        .thenThrow(bindReached);

    // 1) 普通非创建者非 OP：必须被 not-owner 拦截在 validateName/getSpecifiedName 之前
    Player nonOp = mock(Player.class);
    when(nonOp.isOp()).thenReturn(false);
    when(fake.isCreatedBy(nonOp)).thenReturn(false);
    var denied = manager.renameAsync(nonOp, "OldBot", "NewBot", false);
    var deniedErr = denied.handle((v, e) -> e).get(2, TimeUnit.SECONDS);
    assertNotNull(deniedErr);
    verify(nameManager, never()).getSpecifiedName(any(), eq("NewBot"));

    // 2) OP 玩家不是创建者：应通过归属检查进入名称绑定阶段（抛出测试哨兵异常）
    Player op = mock(Player.class);
    when(op.isOp()).thenReturn(true);
    when(fake.isCreatedBy(op)).thenReturn(false);
    var opFuture = manager.renameAsync(op, "OldBot", "NewBot", false);
    var opErr = opFuture.handle((v, e) -> e).get(2, TimeUnit.SECONDS);
    assertEquals(bindReached, opErr, "OP should pass ownership check and reach getSpecifiedName");

    // 3) 控制台：即便 isOp() 打桩为 false，也作为控制台豁免归属检查
    ConsoleCommandSender console = mock(ConsoleCommandSender.class);
    when(console.isOp()).thenReturn(false);
    when(fake.isCreatedBy(console)).thenReturn(false);
    var consoleFuture = manager.renameAsync(console, "OldBot", "NewBot", false);
    var consoleErr = consoleFuture.handle((v, e) -> e).get(2, TimeUnit.SECONDS);
    assertEquals(
        bindReached, consoleErr, "Console should pass ownership check and reach getSpecifiedName");
  }

  @Test
  void countByCreatorReturnsLiveCountWithoutCopyingList() {
    assertEquals(0, playerList.countByCreator("Steve"));
    CommandSender creator = mock(CommandSender.class);
    when(creator.getName()).thenReturn("Steve");
    for (int i = 0; i < 3; i++) {
      Fakeplayer fake = mock(Fakeplayer.class);
      when(fake.getName()).thenReturn("Bot_" + i);
      when(fake.getUUID()).thenReturn(UUID.randomUUID());
      when(fake.getCreator()).thenReturn(creator);
      assertTrue(playerList.add(fake));
    }
    assertEquals(3, playerList.countByCreator("Steve"));
    assertEquals(0, playerList.countByCreator("Alex"));
  }
}
