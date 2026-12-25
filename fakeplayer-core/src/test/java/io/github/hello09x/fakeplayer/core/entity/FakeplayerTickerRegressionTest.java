package io.github.hello09x.fakeplayer.core.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.Injector;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerReplenishManager;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FakeplayerTickerRegressionTest {

  private Object previousMainInstance;
  private Injector injector;
  private ActionManager actionManager;
  private FakeplayerManager manager;
  private FakeplayerReplenishManager replenishManager;
  private FakeplayerConfig config;

  @BeforeEach
  void setUp() throws Exception {
    var instanceField = Main.class.getDeclaredField("instance");
    instanceField.setAccessible(true);
    previousMainInstance = instanceField.get(null);

    var main = mock(Main.class);
    when(main.getLogger())
        .thenReturn(
            java.util.logging.Logger.getLogger(FakeplayerTickerRegressionTest.class.getName()));
    injector = mock(Injector.class);
    var injectorField = Main.class.getDeclaredField("injector");
    injectorField.setAccessible(true);
    injectorField.set(main, injector);
    instanceField.set(null, main);

    actionManager = mock(ActionManager.class);
    manager = mock(FakeplayerManager.class);
    replenishManager = mock(FakeplayerReplenishManager.class);
    config = mock(FakeplayerConfig.class);
    when(injector.getInstance(ActionManager.class)).thenReturn(actionManager);
    when(injector.getInstance(FakeplayerManager.class)).thenReturn(manager);
    when(injector.getInstance(FakeplayerReplenishManager.class)).thenReturn(replenishManager);
    when(injector.getInstance(FakeplayerConfig.class)).thenReturn(config);
    when(config.getEntityTickPerTickLimit()).thenReturn(0);
    when(manager.getSize()).thenReturn(1);
  }

  @AfterEach
  void tearDown() throws Exception {
    var instanceField = Main.class.getDeclaredField("instance");
    instanceField.setAccessible(true);
    instanceField.set(null, previousMainInstance);
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static Object getField(Object target, String name) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    return field.get(target);
  }

  private static void invokeTick(FakeplayerTicker ticker) throws Exception {
    Method method = FakeplayerTicker.class.getDeclaredMethod("tick");
    method.setAccessible(true);
    method.invoke(ticker);
  }

  private static Fakeplayer mockOnlineFake() {
    var fake = mock(Fakeplayer.class);
    var bukkitPlayer = mock(Player.class);
    var handle = mock(NMSServerPlayer.class);
    when(fake.isOnline()).thenReturn(true);
    when(fake.isTicking()).thenReturn(true);
    when(fake.getName()).thenReturn("BotOne");
    when(fake.getPlayer()).thenReturn(bukkitPlayer);
    when(fake.getHandle()).thenReturn(handle);
    return fake;
  }

  @Test
  void lifespanExpiryDoesNotDependOnNmsTickCountModulo20() throws Exception {
    var fake = mockOnlineFake();
    when(fake.getTickCount()).thenReturn(37);
    var taskHandle = mock(TaskHandle.class);

    var ticker = new FakeplayerTicker(fake, 60_000L);
    setField(ticker, "removeAt", System.currentTimeMillis() - 5_000L);
    setField(ticker, "task", taskHandle);

    invokeTick(ticker);

    verify(manager, times(1)).remove("BotOne", "lifespan ends");
    verify(taskHandle, times(1)).cancel();
    verify(fake.getHandle(), never()).doTick();
  }

  @Test
  void toolMaintenanceUsesSchedulerCountNotNmsTickCount() throws Exception {
    try (var bukkit = mockStatic(Bukkit.class)) {
      bukkit.when(Bukkit::getCurrentTick).thenReturn(123);
      var fake = mockOnlineFake();
      when(fake.getTickCount()).thenReturn(37);
      var bukkitPlayer = fake.getPlayer();
      when(replenishManager.isReplaceTools(bukkitPlayer)).thenReturn(true);
      when(replenishManager.isReplenish(bukkitPlayer)).thenReturn(true);

      var ticker = new FakeplayerTicker(fake, 0L);
      setField(ticker, "firstTick", false);

      invokeTick(ticker);

      verify(replenishManager, times(1)).replaceWornTool(bukkitPlayer);
      verify(replenishManager, times(1)).replenishTools(bukkitPlayer);
      verify(actionManager, times(1)).tick(bukkitPlayer);
    }
  }

  @Test
  void firstTickRetriesWhenTeleportAsyncReturnsFalseOrFails() throws Exception {
    try (var schedulers = mockStatic(Schedulers.class)) {
      var fake = mockOnlineFake();
      var bukkitPlayer = fake.getPlayer();
      var handle = fake.getHandle();
      var world = mock(World.class);
      var loc = new Location(world, 10.0, 64.0, 20.0, 30.0f, 15.0f);
      when(bukkitPlayer.getLocation()).thenReturn(loc);
      when(handle.getX()).thenReturn(10.0);
      when(handle.getY()).thenReturn(64.0);
      when(handle.getZ()).thenReturn(20.0);

      when(bukkitPlayer.teleportAsync(any(Location.class)))
          .thenReturn(CompletableFuture.completedFuture(false));
      schedulers
          .when(() -> Schedulers.entity(any(), any(), any()))
          .thenReturn(mock(TaskHandle.class));

      var ticker = new FakeplayerTicker(fake, 0L);

      invokeTick(ticker);
      assertTrue((boolean) getField(ticker, "firstTick"));
      verify(handle, never())
          .absMoveTo(anyDouble(), anyDouble(), anyDouble(), anyFloat(), anyFloat());
      verify(handle, times(1)).doTick();
      schedulers.verify(() -> Schedulers.entity(any(), any(), any()), never());

      var failed = new CompletableFuture<Boolean>();
      failed.completeExceptionally(new IllegalStateException("teleport failed"));
      when(bukkitPlayer.teleportAsync(any(Location.class))).thenReturn(failed);
      invokeTick(ticker);
      assertTrue((boolean) getField(ticker, "firstTick"));
      schedulers.verify(() -> Schedulers.entity(any(), any(), any()), never());

      when(bukkitPlayer.teleportAsync(any(Location.class)))
          .thenReturn(CompletableFuture.completedFuture(true));
      schedulers
          .when(
              () ->
                  Schedulers.entity(eq(Main.getInstance()), eq(bukkitPlayer), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                ((Runnable) inv.getArgument(2)).run();
                return mock(TaskHandle.class);
              });

      invokeTick(ticker);
      assertFalse((boolean) getField(ticker, "firstTick"));
      verify(handle, times(1)).absMoveTo(10.0, 64.0, 20.0, 30.0f, 15.0f);
      schedulers.verify(
          () -> Schedulers.entity(eq(Main.getInstance()), eq(bukkitPlayer), any(Runnable.class)),
          times(1));
    }
  }
}
