package io.github.hello09x.fakeplayer.core.manager;

import static net.kyori.adventure.text.Component.text;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.Injector;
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
import io.github.hello09x.fakeplayer.core.manager.naming.SequenceName;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerSkinRepository;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import java.util.UUID;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("bukkit-static")
class FakeplayerManagerTest {

  @FunctionalInterface
  private interface ThrowingConsumer<T> {
    void accept(T context) throws Exception;
  }

  private record TestContext(
      Main plugin,
      Server server,
      NameManager nameManager,
      FakeplayerList playerList,
      FakeplayerManager manager) {}

  private static void withContext(ThrowingConsumer<TestContext> action) throws Exception {
    var plugin = mock(Main.class);
    var server = mock(Server.class);
    var injector = mock(Injector.class);
    when(plugin.getLogger()).thenReturn(Logger.getLogger(FakeplayerManagerTest.class.getName()));

    // Mocking the plugin skips onLoad. Use real static fields so worker threads see them too.
    var serverField = Bukkit.class.getDeclaredField("server");
    var pluginField = Main.class.getDeclaredField("instance");
    var injectorField = Main.class.getDeclaredField("injector");
    serverField.setAccessible(true);
    pluginField.setAccessible(true);
    injectorField.setAccessible(true);
    var previousServer = serverField.get(null);
    var previousPlugin = pluginField.get(null);
    injectorField.set(plugin, injector);
    try {
      serverField.set(null, server);
      pluginField.set(null, plugin);

      var nameManager = mock(NameManager.class);
      var playerList = new FakeplayerList();
      var manager =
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

      action.accept(new TestContext(plugin, server, nameManager, playerList, manager));
    } finally {
      pluginField.set(null, previousPlugin);
      serverField.set(null, previousServer);
    }
  }

  private static Fakeplayer mockFakeplayer(String name, CommandSender creator) {
    var uuid = UUID.randomUUID();
    var sequenceName = new SequenceName("bots", 1, uuid, name);
    var player = mock(Player.class);
    when(player.getUniqueId()).thenReturn(uuid);
    when(player.getName()).thenReturn(name);

    var fakeplayer = mock(Fakeplayer.class);
    when(fakeplayer.getName()).thenReturn(name);
    when(fakeplayer.getUUID()).thenReturn(uuid);
    when(fakeplayer.getCreator()).thenReturn(creator);
    when(fakeplayer.getPlayer()).thenReturn(player);
    when(fakeplayer.getSequenceName()).thenReturn(sequenceName);
    return fakeplayer;
  }

  @Test
  void removeAllContinuesWhenOneTargetFails() throws Exception {
    withContext(
        ctx -> {
          when(ctx.plugin().isEnabled()).thenReturn(true);
          when(ctx.server().isOwnedByCurrentRegion(any(Entity.class))).thenReturn(true);

          var creator = mock(CommandSender.class);
          when(creator.getName()).thenReturn("creator");

          var failing = mockFakeplayer("failing_bot", creator);
          when(failing.cancelSpawn()).thenThrow(new RuntimeException("cancel failed"));

          var healthy = mockFakeplayer("healthy_bot", creator);
          when(healthy.cancelSpawn()).thenReturn(false);
          when(healthy.getPlayer().isConnected()).thenReturn(true);
          when(healthy.getPlayer().isOnline()).thenReturn(false);

          ctx.playerList().add(failing);
          ctx.playerList().add(healthy);

          int count = ctx.manager().removeAll("cleanup");

          assertEquals(2, count);
          verify(healthy.getPlayer()).kick(any(Component.class));
          assertNull(ctx.playerList().getByUUID(healthy.getUUID()));
          verify(ctx.nameManager()).unregister(healthy.getSequenceName());
        });
  }

  @Test
  void removeOnOwnerSkipsOffThreadEntityCleanupWhenRunningAndReleasesOffline() throws Exception {
    withContext(
        ctx -> {
          when(ctx.plugin().isEnabled()).thenReturn(true);
          when(ctx.server().isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);

          var creator = mock(CommandSender.class);
          when(creator.getName()).thenReturn("creator");

          var onlineFp = mockFakeplayer("online_bot", creator);
          var onlineScheduler = mock(EntityScheduler.class);
          when(onlineFp.getPlayer().getScheduler()).thenReturn(onlineScheduler);
          when(onlineScheduler.run(eq(ctx.plugin()), any(), any())).thenReturn(null);
          when(onlineFp.getPlayer().isOnline()).thenReturn(true);

          var offlineFp = mockFakeplayer("offline_bot", creator);
          var offlineScheduler = mock(EntityScheduler.class);
          when(offlineFp.getPlayer().getScheduler()).thenReturn(offlineScheduler);
          when(offlineScheduler.run(eq(ctx.plugin()), any(), any())).thenReturn(null);
          when(offlineFp.getPlayer().isOnline()).thenReturn(false);

          ctx.playerList().add(onlineFp);
          ctx.playerList().add(offlineFp);

          assertTrue(ctx.manager().remove("online_bot", text("test")));
          verify(onlineFp.getPlayer(), never()).kick(any(Component.class));
          assertNotNull(ctx.playerList().getByUUID(onlineFp.getUUID()));
          verify(ctx.nameManager(), never()).unregister(onlineFp.getSequenceName());

          assertTrue(ctx.manager().remove("offline_bot", text("test")));
          verify(offlineFp.getPlayer(), never()).kick(any(Component.class));
          assertNull(ctx.playerList().getByUUID(offlineFp.getUUID()));
          verify(ctx.nameManager()).unregister(offlineFp.getSequenceName());
        });
  }

  @Test
  void removeAllDuringOnDisableHandlesUnsupportedOperationOnKick() throws Exception {
    withContext(
        ctx -> {
          when(ctx.plugin().isEnabled()).thenReturn(false);

          var creator = mock(CommandSender.class);
          when(creator.getName()).thenReturn("creator");

          var fakeplayer = mockFakeplayer("disable_bot", creator);
          var target = fakeplayer.getPlayer();
          when(fakeplayer.cancelSpawn()).thenReturn(false);
          when(target.isConnected()).thenReturn(true);
          when(target.isOnline()).thenReturn(true);
          doThrow(new UnsupportedOperationException("kick unsupported"))
              .when(target)
              .kick(any(Component.class));

          ctx.playerList().add(fakeplayer);

          ctx.manager().onDisable();

          assertNull(ctx.playerList().getByUUID(fakeplayer.getUUID()));
          verify(ctx.nameManager()).unregister(fakeplayer.getSequenceName());
        });
  }
}
