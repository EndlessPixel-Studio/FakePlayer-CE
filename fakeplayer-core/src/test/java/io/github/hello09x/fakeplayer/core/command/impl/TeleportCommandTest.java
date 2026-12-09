package io.github.hello09x.fakeplayer.core.command.impl;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.jorel.commandapi.executors.CommandArguments;
import io.github.hello09x.fakeplayer.core.Main;
import io.papermc.paper.threadedregions.scheduler.EntityScheduler;
import io.papermc.paper.threadedregions.scheduler.RegionScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

@ResourceLock("bukkit-static")
class TeleportCommandTest {

  @Test
  void tphereUsesTeleportAsyncOnPaper() throws Exception {
    var plugin = mock(Main.class);
    var server = mock(Server.class);
    var regionScheduler = mock(RegionScheduler.class);
    when(plugin.getLogger()).thenReturn(Logger.getLogger(TeleportCommandTest.class.getName()));
    when(server.getRegionScheduler()).thenReturn(regionScheduler);
    when(regionScheduler.run(eq(plugin), any(Location.class), any()))
        .thenAnswer(
            inv -> {
              ((Consumer<?>) inv.getArgument(2)).accept(null);
              return mock(ScheduledTask.class);
            });

    var serverField = Bukkit.class.getDeclaredField("server");
    var pluginField = Main.class.getDeclaredField("instance");
    serverField.setAccessible(true);
    pluginField.setAccessible(true);
    var prevServer = serverField.get(null);
    var prevPlugin = pluginField.get(null);
    try {
      serverField.set(null, server);
      pluginField.set(null, plugin);

      var command = new TeleportCommand();
      var world = mock(World.class);
      var sender = mock(Player.class);
      var fake = mock(Player.class);
      var senderLoc = new Location(world, 10, 64, 20);
      var fakeLoc = new Location(world, 0, 64, 0);

      when(sender.getLocation()).thenReturn(senderLoc);
      when(fake.getLocation()).thenReturn(fakeLoc);
      when(fake.teleportAsync(any(Location.class)))
          .thenReturn(CompletableFuture.completedFuture(true));
      when(sender.teleportAsync(any(Location.class)))
          .thenReturn(CompletableFuture.completedFuture(true));

      var fakeSched = mock(EntityScheduler.class);
      when(fake.getScheduler()).thenReturn(fakeSched);
      when(fakeSched.run(eq(plugin), any(), any()))
          .thenAnswer(
              inv -> {
                ((Consumer<?>) inv.getArgument(1)).accept(null);
                return mock(ScheduledTask.class);
              });

      var args = mock(CommandArguments.class);
      when(args.get("name")).thenReturn(fake);

      command.tphere(sender, args);
      verify(fake).teleportAsync(senderLoc);
      verify(fake, never()).teleport(any(Location.class));
      verify(world).playSound(senderLoc, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, 1F);

      command.tp(sender, args);
      verify(sender, timeout(1000)).teleportAsync(fakeLoc);
      verify(sender, never()).teleport(any(Location.class));

      command.tps(sender, args);
      verify(fake, timeout(1000).times(2)).teleportAsync(senderLoc);
      verify(sender, timeout(1000).times(2)).teleportAsync(fakeLoc);
    } finally {
      pluginField.set(null, prevPlugin);
      serverField.set(null, prevServer);
    }
  }
}
