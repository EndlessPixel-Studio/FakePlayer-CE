package io.github.hello09x.fakeplayer.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.Injector;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.api.spi.NMSNetwork;
import io.github.hello09x.fakeplayer.api.spi.NMSServer;
import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.compat.login.LoginCompatManager;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.listener.SpawnTeleportGuard;
import io.github.hello09x.fakeplayer.core.manager.naming.SequenceName;
import io.papermc.paper.threadedregions.scheduler.AsyncScheduler;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler;
import io.papermc.paper.threadedregions.scheduler.RegionScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.logging.Logger;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@ResourceLock("bukkit-static")
class FakeplayerSpawnTest {

  @ParameterizedTest
  @CsvSource({
    "1.20.1, false, INSERTION_FAILURE",
    "1.21.11, false, INSERTION_FAILURE",
    "1.21.11, true, INSERTION_FAILURE",
    "26.1.2, true, INSERTION_FAILURE",
    "26.1.2, true, CANCELLED",
    "26.1.2, true, TELEPORT_SUCCESS",
    "26.1.2, true, TELEPORT_REJECTED"
  })
  void respectsPlacementAndTeleportLifecycle(String version, boolean crossWorld, Outcome outcome)
      throws Exception {
    var plugin = mock(Main.class);
    var server = mock(Server.class);
    var injector = mock(Injector.class);
    when(plugin.getLogger()).thenReturn(Logger.getLogger(FakeplayerSpawnTest.class.getName()));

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
      assertInsertionMatchesScheduledChunk(plugin, server, injector, version, crossWorld, outcome);
    } finally {
      pluginField.set(null, previousPlugin);
      serverField.set(null, previousServer);
    }
  }

  private void assertInsertionMatchesScheduledChunk(
      Main plugin,
      Server server,
      Injector injector,
      String version,
      boolean crossWorld,
      Outcome outcome)
      throws Exception {
    // Mockito initializes FakeplayerConfig, whose static logger reads Main.getInstance().
    var config = mock(FakeplayerConfig.class);
    var initialWorld = mock(World.class, "initial world");
    var requestedWorld = crossWorld ? mock(World.class, "requested world") : initialWorld;
    var requestedSpawn = new Location(requestedWorld, -6367.5, 64, 3152.5);
    var initialPosition = new Location(initialWorld, 0, 64, 0);

    var chunk = mock(Chunk.class);
    var load = new CompletableFuture<Chunk>();
    var requestedLoad = new CountDownLatch(1);
    when(initialWorld.getChunkAtAsync(0, 0, true))
        .thenAnswer(
            invocation -> {
              requestedLoad.countDown();
              return load;
            });
    when(initialWorld.isChunkLoaded(0, 0)).thenReturn(true);
    when(chunk.getLoadLevel()).thenReturn(Chunk.LoadLevel.ENTITY_TICKING);

    var player = mock(Player.class);
    var bridge = mock(NMSBridge.class);
    var nmsServer = mock(NMSServer.class);
    var handle = mock(NMSServerPlayer.class);
    var network = mock(NMSNetwork.class);
    var loginCompat = mock(LoginCompatManager.class);
    var pluginManager = mock(PluginManager.class);
    var identity = new SequenceName("bots", 1, UUID.randomUUID(), "test_bot");

    when(injector.getInstance(FakeplayerConfig.class)).thenReturn(config);
    when(injector.getInstance(NMSBridge.class)).thenReturn(bridge);
    when(injector.getInstance(LoginCompatManager.class)).thenReturn(loginCompat);
    when(bridge.fromServer(server)).thenReturn(nmsServer);
    when(nmsServer.newPlayer(eq(identity.uuid()), eq(identity.name()), isNull()))
        .thenReturn(handle);
    when(handle.getPlayer()).thenReturn(player);
    when(player.getLocation()).thenAnswer(invocation -> initialPosition.clone());
    when(player.getWorld()).thenReturn(initialWorld);
    when(server.getMinecraftVersion()).thenReturn(version);
    when(player.getUniqueId()).thenReturn(identity.uuid());
    when(player.getName()).thenReturn(identity.name());
    when(config.getNameStyleColor()).thenReturn(NamedTextColor.WHITE);
    when(config.getNameStyleDecorations()).thenReturn(List.of());
    var guard = mock(SpawnTeleportGuard.class);
    when(injector.getInstance(SpawnTeleportGuard.class)).thenReturn(guard);
    when(server.getPluginManager()).thenReturn(pluginManager);
    when(loginCompat.prepare(eq(player), any())).thenReturn(true);
    when(loginCompat.afterPreLogin(player)).thenReturn(true);
    when(bridge.createNetwork(any())).thenReturn(network);

    var async = mock(AsyncScheduler.class);
    var global = mock(GlobalRegionScheduler.class);
    var region = mock(RegionScheduler.class);
    var entity = mock(EntityScheduler.class);
    when(player.getScheduler()).thenReturn(entity);
    var task = mock(ScheduledTask.class);
    var activeRegion = new ThreadLocal<WorldChunk>();
    when(entity.run(eq(plugin), any(), any()))
        .thenAnswer(
            invocation -> {
              invocation.<Consumer<ScheduledTask>>getArgument(1).accept(task);
              return task;
            });
    when(server.getAsyncScheduler()).thenReturn(async);
    when(server.getGlobalRegionScheduler()).thenReturn(global);
    when(server.getRegionScheduler()).thenReturn(region);
    when(server.isOwnedByCurrentRegion(any(Location.class)))
        .thenAnswer(
            invocation -> WorldChunk.at(invocation.getArgument(0)).equals(activeRegion.get()));
    when(async.runNow(eq(plugin), any()))
        .thenAnswer(
            invocation -> {
              invocation.<Consumer<ScheduledTask>>getArgument(1).accept(task);
              return task;
            });
    when(global.run(eq(plugin), any()))
        .thenAnswer(
            invocation -> {
              invocation.<Consumer<ScheduledTask>>getArgument(1).accept(task);
              return task;
            });
    when(region.run(eq(plugin), any(Location.class), any()))
        .thenAnswer(
            invocation -> {
              activeRegion.set(WorldChunk.at(invocation.getArgument(1)));
              try {
                invocation.<Consumer<ScheduledTask>>getArgument(2).accept(task);
              } finally {
                activeRegion.remove();
              }
              return task;
            });

    // Folia checks ownership using the entity's current block position during insertion.
    var insertionChunk = new AtomicReference<WorldChunk>();
    var scheduledChunk = new AtomicReference<WorldChunk>();
    var reachedInsertion = new IllegalStateException("Reached the insertion boundary");
    when(network.placeNewPlayer(eq(server), any(Player.class), eq(handle)))
        .thenAnswer(
            invocation -> {
              var joiningPlayer = invocation.<Player>getArgument(1);
              insertionChunk.set(WorldChunk.at(joiningPlayer.getLocation()));
              scheduledChunk.set(activeRegion.get());
              if (outcome == Outcome.INSERTION_FAILURE) {
                throw reachedInsertion;
              }
              return null;
            });

    var fakeplayer = new Fakeplayer(mock(CommandSender.class), "127.0.0.1", identity, -1);
    var option =
        new SpawnOption(
            requestedSpawn,
            false,
            false,
            false,
            false,
            false,
            false,
            false,
            false,
            false,
            false,
            -1);
    var teleport = new CompletableFuture<Boolean>();
    var startedTeleport = new CountDownLatch(1);
    when(player.teleportAsync(requestedSpawn))
        .thenAnswer(
            invocation -> {
              startedTeleport.countDown();
              return teleport;
            });
    var spawn = fakeplayer.spawnAsync(option);
    assertTrue(requestedLoad.await(10, TimeUnit.SECONDS));
    verify(network, never()).placeNewPlayer(eq(server), eq(player), eq(handle));
    if (outcome == Outcome.CANCELLED) {
      fakeplayer.cancelSpawn();
      spawn
          .handle(
              (ignored, error) -> {
                assertNotNull(error);
                return null;
              })
          .get(10, TimeUnit.SECONDS);
      load.complete(chunk);
      verify(network, never()).placeNewPlayer(eq(server), eq(player), eq(handle));
      verify(loginCompat).cleanup(player);
      return;
    }
    load.complete(chunk);
    if (outcome == Outcome.TELEPORT_SUCCESS || outcome == Outcome.TELEPORT_REJECTED) {
      assertTrue(startedTeleport.await(10, TimeUnit.SECONDS));
      assertFalse(spawn.isDone());
      verify(handle, never()).markClientLoaded();
      teleport.complete(outcome == Outcome.TELEPORT_SUCCESS);
      if (outcome == Outcome.TELEPORT_SUCCESS) {
        spawn.get(10, TimeUnit.SECONDS);
        verify(handle).markClientLoaded();
      } else {
        assertThrows(ExecutionException.class, () -> spawn.get(10, TimeUnit.SECONDS));
        verify(handle, never()).markClientLoaded();
      }
      verify(guard).end(player);
      return;
    }
    var failure = assertThrows(ExecutionException.class, () -> spawn.get(10, TimeUnit.SECONDS));

    assertSame(reachedInsertion, failure.getCause(), "Spawn should reach the NMS adapter");
    assertNotNull(scheduledChunk.get(), "Insertion must run inside a region task");
    assertEquals(WorldChunk.at(initialPosition), scheduledChunk.get(), "Scheduled insertion chunk");
    assertEquals(scheduledChunk.get(), insertionChunk.get(), "Player chunk at NMS insertion");
  }

  private enum Outcome {
    INSERTION_FAILURE,
    CANCELLED,
    TELEPORT_SUCCESS,
    TELEPORT_REJECTED
  }

  private record WorldChunk(World world, int x, int z) {
    private static WorldChunk at(Location location) {
      return new WorldChunk(
          location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }
  }
}
