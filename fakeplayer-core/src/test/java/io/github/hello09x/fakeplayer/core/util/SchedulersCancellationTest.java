package io.github.hello09x.fakeplayer.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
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
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class SchedulersCancellationTest {

  @Test
  void cancellingTokenInterruptsCallAtLoadedImmediately() throws Exception {
    try (var platforms = mockStatic(Platforms.class)) {
      var scheduler = mock(PlatformScheduler.class);
      var platform = mock(ServerPlatform.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);
      platforms.when(Platforms::current).thenReturn(platform);
      when(platform.isSpigot()).thenReturn(true);

      var queued = new AtomicReference<Runnable>();
      var handle = mock(TaskHandle.class);
      when(scheduler.runAt(any(), any(), any()))
          .thenAnswer(
              inv -> {
                queued.set(inv.getArgument(2));
                return handle;
              });

      var plugin = mock(Plugin.class);
      var world = mock(World.class);
      var location = mock(Location.class);
      when(location.getWorld()).thenReturn(world);
      var cancellation = new CompletableFuture<Void>();
      var executions = new AtomicInteger();

      var result =
          Schedulers.callAtLoaded(plugin, location, cancellation, executions::incrementAndGet);
      assertFalse(result.isDone());
      verify(scheduler, times(1)).runAt(eq(plugin), eq(location), any(Runnable.class));

      cancellation.cancel(true);

      assertThrows(CancellationException.class, () -> result.get(1, TimeUnit.SECONDS));
      assertTrue(result.isCancelled());
      verify(handle).cancel();

      queued.get().run();
      assertEquals(0, executions.get());
    }
  }

  @Test
  void exceptionalCompletionOfTokenAlsoCancelsCallAtLoaded() throws Exception {
    try (var platforms = mockStatic(Platforms.class)) {
      var scheduler = mock(PlatformScheduler.class);
      var platform = mock(ServerPlatform.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);
      platforms.when(Platforms::current).thenReturn(platform);
      when(platform.isSpigot()).thenReturn(true);

      var queued = new AtomicReference<Runnable>();
      when(scheduler.runAt(any(), any(), any()))
          .thenAnswer(
              inv -> {
                queued.set(inv.getArgument(2));
                return mock(TaskHandle.class);
              });

      var location = mock(Location.class);
      when(location.getWorld()).thenReturn(mock(World.class));
      var cancellation = new CompletableFuture<Void>();
      var executions = new AtomicInteger();

      var result =
          Schedulers.callAtLoaded(
              mock(Plugin.class), location, cancellation, executions::incrementAndGet);
      cancellation.completeExceptionally(new IllegalStateException("abort"));

      assertThrows(CancellationException.class, () -> result.get(1, TimeUnit.SECONDS));
      queued.get().run();
      assertEquals(0, executions.get());
    }
  }

  @Test
  void normalCompletionOfTokenDoesNotCancelRunningTask() throws Exception {
    try (var platforms = mockStatic(Platforms.class)) {
      var scheduler = mock(PlatformScheduler.class);
      var platform = mock(ServerPlatform.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);
      platforms.when(Platforms::current).thenReturn(platform);
      when(platform.isSpigot()).thenReturn(true);

      var queued = new AtomicReference<Runnable>();
      var handle = mock(TaskHandle.class);
      when(scheduler.runAt(any(), any(), any()))
          .thenAnswer(
              inv -> {
                queued.set(inv.getArgument(2));
                return handle;
              });

      var location = mock(Location.class);
      when(location.getWorld()).thenReturn(mock(World.class));
      var cancellation = new CompletableFuture<Void>();

      var result = Schedulers.callAtLoaded(mock(Plugin.class), location, cancellation, () -> "ok");
      assertFalse(result.isDone());

      queued.get().run();
      assertEquals("ok", result.getNow(null));
      assertFalse(result.isCancelled());

      cancellation.complete(null);
      assertEquals("ok", result.getNow(null));
      verify(handle, never()).cancel();
    }
  }

  @Test
  void submitCompletesFutureSynchronouslyOnCallbackThread() throws Exception {
    var queued = new AtomicReference<Runnable>();
    var result =
        Schedulers.submit(
            (callback, fail) -> {
              queued.set(callback);
              return mock(TaskHandle.class);
            },
            () -> 42,
            30_000);

    queued.get().run();
    assertTrue(result.isDone());
    assertEquals(42, result.get());

    var failure = new IllegalStateException("boom");
    var failing =
        Schedulers.submit(
            (callback, fail) -> {
              queued.set(callback);
              return mock(TaskHandle.class);
            },
            () -> {
              throw failure;
            },
            30_000);
    queued.get().run();
    assertTrue(failing.isDone());
    var error = assertThrows(ExecutionException.class, failing::get);
    assertEquals(failure, error.getCause());
  }

  @Test
  void defaultCallGlobalAndCallAsyncRegisterWithPlatformDirectlyAndPropagateCancel()
      throws Exception {
    try (var platforms = mockStatic(Platforms.class)) {
      var scheduler = mock(PlatformScheduler.class);
      platforms.when(Platforms::scheduler).thenReturn(scheduler);

      var globalTask = new AtomicReference<Runnable>();
      var globalHandle = mock(TaskHandle.class);
      when(scheduler.runGlobal(any(), any()))
          .thenAnswer(
              inv -> {
                globalTask.set(inv.getArgument(1));
                return globalHandle;
              });
      var asyncTask = new AtomicReference<Runnable>();
      var asyncHandle = mock(TaskHandle.class);
      when(scheduler.runAsync(any(), any()))
          .thenAnswer(
              inv -> {
                asyncTask.set(inv.getArgument(1));
                return asyncHandle;
              });

      var plugin = mock(Plugin.class);
      var globalFuture = Schedulers.callGlobal(plugin, () -> "global-ok");
      verify(scheduler, times(1)).runGlobal(eq(plugin), any(Runnable.class));
      globalTask.get().run();
      assertEquals("global-ok", globalFuture.get(1, TimeUnit.SECONDS));
      verify(globalHandle, never()).cancel();

      var asyncFuture = Schedulers.callAsync(plugin, () -> "async-ok");
      verify(scheduler, times(1)).runAsync(eq(plugin), any(Runnable.class));
      asyncFuture.cancel(false);
      verify(asyncHandle).cancel();

      asyncTask.get().run();
      assertTrue(asyncFuture.isCancelled());
    }
  }
}
