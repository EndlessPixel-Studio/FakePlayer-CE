package io.github.hello09x.fakeplayer.core.util;

import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.platform.PaperPlatformScheduler;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 跨平台的调度门面。
 *
 * <p>真正的调度由 {@link io.github.hello09x.fakeplayer.core.platform.Platforms#scheduler()} 提供的平台实现完成:
 * Paper 及其上游分支 (含 Folia) 使用 PaperAPI 的全局/区域/实体/异步调度器, Spigot 使用 Bukkit 调度器。本类提供异步任务结果。
 *
 * <p>线程上下文选择：
 *
 * <ul>
 *   <li>{@link #global}：与具体实体/坐标无关的服务器级任务。
 *   <li>{@link #entity}：实体绑定任务（在 Paper/Folia 上会跟随实体传送）；操作某个玩家/假人优先走这里。
 *   <li>{@link #at}：按坐标的区域任务。
 *   <li>{@link #async}：异步任务（数据库/网络等），不得触碰实体或世界状态。
 * </ul>
 */
public final class Schedulers {

  /**
   * 阻塞等待被调度任务的上限。
   *
   * <p>插件停用、服务端关服或任务被取消时, 目标线程可能永远不会执行这个任务, 无上限的 {@code park()} 会把调用线程永久挂起; 超过这个时间就让它失败。
   */
  public static final long AWAIT_TIMEOUT_MILLIS = 30_000L;

  private Schedulers() {}

  // ------------------------------------------------------------------ global

  public static @NotNull TaskHandle global(@NotNull Plugin plugin, @NotNull Runnable task) {
    return Platforms.scheduler().runGlobal(plugin, task);
  }

  public static @NotNull TaskHandle globalLater(
      @NotNull Plugin plugin, long delayTicks, @NotNull Runnable task) {
    return Platforms.scheduler().runGlobalLater(plugin, delayTicks, task);
  }

  public static @NotNull TaskHandle globalTimer(
      @NotNull Plugin plugin, long initialDelayTicks, long periodTicks, @NotNull Runnable task) {
    return Platforms.scheduler().runGlobalTimer(plugin, initialDelayTicks, periodTicks, task);
  }

  // ------------------------------------------------------------------- entity

  /**
   * @return 调度成功返回任务句柄；实体已被移除时返回 {@code null}（与 {@code EntityScheduler} 一致）。
   */
  public static @Nullable TaskHandle entity(
      @NotNull Plugin plugin, @NotNull Entity entity, @NotNull Runnable task) {
    return Platforms.scheduler().runEntity(plugin, entity, task);
  }

  public static @Nullable TaskHandle entityLater(
      @NotNull Plugin plugin, @NotNull Entity entity, long delayTicks, @NotNull Runnable task) {
    return Platforms.scheduler().runEntityLater(plugin, entity, delayTicks, task);
  }

  public static @Nullable TaskHandle entityTimer(
      @NotNull Plugin plugin,
      @NotNull Entity entity,
      long initialDelayTicks,
      long periodTicks,
      @NotNull Runnable task) {
    return Platforms.scheduler()
        .runEntityTimer(plugin, entity, initialDelayTicks, periodTicks, task);
  }

  /**
   * 在 owner 所属线程执行任务: 若 owner 是实体(如 Player)则用其实体调度器, 否则退回全局区域。
   *
   * <p>用于「向某个玩家/控制台回执」这类场景。
   */
  public static @NotNull TaskHandle runFor(
      @NotNull Plugin plugin, @Nullable Object owner, @NotNull Runnable task) {
    if (owner instanceof Entity entity) {
      var scheduled = entity(plugin, entity, task);
      if (scheduled != null) {
        return scheduled;
      }
    }
    return global(plugin, task);
  }

  // --------------------------------------------------------------------- region

  public static @NotNull TaskHandle at(
      @NotNull Plugin plugin, @NotNull Location location, @NotNull Runnable task) {
    return Platforms.scheduler().runAt(plugin, location, task);
  }

  public static @NotNull CompletableFuture<Void> callAt(
      @NotNull Plugin plugin, @NotNull Location location, @NotNull Runnable task) {
    return callAt(
        plugin,
        location,
        (Callable<Void>)
            () -> {
              task.run();
              return null;
            });
  }

  /** 在指定坐标所属的区域线程执行并返回结果（区块级实体操作必须在此进行）。 */
  public static <T> @NotNull CompletableFuture<T> callAt(
      @NotNull Plugin plugin, @NotNull Location location, @NotNull Callable<T> task) {
    return submit(callback -> at(plugin, location, callback), task);
  }

  /** Wait for the insertion chunk before running on its owning thread. */
  public static <T> @NotNull CompletableFuture<T> callAtLoaded(
      @NotNull Plugin plugin,
      @NotNull Location location,
      @NotNull CompletableFuture<Void> cancellation,
      @NotNull Callable<T> task) {
    var world = location.getWorld();
    if (world == null) {
      return CompletableFuture.failedFuture(
          new IllegalArgumentException("Missing insertion world"));
    }
    int x = location.getBlockX() >> 4;
    int z = location.getBlockZ() >> 4;
    var result = new CompletableFuture<T>();
    return submit(
        (callback, fail) -> {
          cancellation.thenRun(() -> fail.accept(new CancellationException("Spawn cancelled")));
          if (result.isDone()) {
            return null;
          }
          if (Platforms.current().isSpigot()) {
            return at(plugin, location, callback);
          }
          world
              .getChunkAtAsync(x, z, true)
              .whenComplete(
                  (chunk, error) -> {
                    if (error != null) {
                      fail.accept(error);
                    } else if (chunk == null) {
                      fail.accept(new IllegalStateException("Insertion chunk unavailable"));
                    } else if (!result.isDone()) {
                      Runnable ready =
                          () ->
                              new InsertionChunk(plugin, world, x, z)
                                  .await(location, chunk, result, callback, fail);
                      try {
                        if (Bukkit.isOwnedByCurrentRegion(location)) {
                          ready.run();
                        } else {
                          at(plugin, location, ready);
                        }
                      } catch (RuntimeException schedulingError) {
                        fail.accept(schedulingError);
                      }
                    }
                  });
          return null;
        },
        task,
        AWAIT_TIMEOUT_MILLIS,
        result);
  }

  private record InsertionChunk(Plugin plugin, World world, int x, int z) {
    // Each chunk's ticket is acquired, shared and released on that chunk's owning thread.
    private static final Map<InsertionChunk, Ticket> TICKETS = new ConcurrentHashMap<>();

    private boolean isReady(Location location, Chunk chunk) {
      // BORDER loads the chunk sufficiently for player insertion/placement even without entity
      // ticking, and isOwnedByCurrentRegion guarantees the current thread owns the target region.
      var level = chunk.getLoadLevel();
      return Bukkit.isOwnedByCurrentRegion(location)
          && world.isChunkLoaded(x, z)
          && (level == Chunk.LoadLevel.BORDER
              || level == Chunk.LoadLevel.TICKING
              || level == Chunk.LoadLevel.ENTITY_TICKING);
    }

    private void await(
        Location location,
        Chunk chunk,
        CompletableFuture<?> result,
        Runnable callback,
        Consumer<Throwable> fail) {
      if (result.isDone()) {
        return;
      }
      try {
        if (isReady(location, chunk)) {
          callback.run();
          return;
        }
        // Hold the chunk at entity-ticking level while the server promotes its load status.
        var ticket =
            TICKETS.computeIfAbsent(
                this, key -> new Ticket(world.addPluginChunkTicket(x, z, plugin)));
        ticket.users++;
        poll(location, chunk, result, callback, fail, ticket);
      } catch (RuntimeException error) {
        fail.accept(error);
      }
    }

    private void poll(
        Location location,
        Chunk chunk,
        CompletableFuture<?> result,
        Runnable callback,
        Consumer<Throwable> fail,
        Ticket ticket) {
      boolean waiting = false;
      try {
        if (!result.isDone()) {
          if (isReady(location, chunk)) {
            callback.run();
          } else {
            PaperPlatformScheduler.runAtNextTick(
                plugin, world, x, z, () -> poll(location, chunk, result, callback, fail, ticket));
            waiting = true;
          }
        }
      } catch (RuntimeException error) {
        fail.accept(error);
      } finally {
        if (!waiting && --ticket.users == 0) {
          TICKETS.remove(this);
          if (ticket.added) {
            world.removePluginChunkTicket(x, z, plugin);
          }
        }
      }
    }

    private static final class Ticket {
      private final boolean added;
      private int users;

      private Ticket(boolean added) {
        this.added = added;
      }
    }
  }

  // ---------------------------------------------------------------------- async

  public static @NotNull TaskHandle async(@NotNull Plugin plugin, @NotNull Runnable task) {
    return Platforms.scheduler().runAsync(plugin, task);
  }

  public static @NotNull TaskHandle asyncTimer(
      @NotNull Plugin plugin, long initialDelayTicks, long periodTicks, @NotNull Runnable task) {
    return Platforms.scheduler().runAsyncTimer(plugin, initialDelayTicks, periodTicks, task);
  }

  // ------------------------------------------------------- scheduled results

  public static @NotNull CompletableFuture<Void> callGlobal(
      @NotNull Plugin plugin, @NotNull Runnable task) {
    return callGlobal(
        plugin,
        (Callable<Void>)
            () -> {
              task.run();
              return null;
            });
  }

  public static <T> @NotNull CompletableFuture<T> callGlobal(
      @NotNull Plugin plugin, @NotNull Callable<T> task) {
    return callGlobal(plugin, task, ForkJoinPool.commonPool());
  }

  public static <T> @NotNull CompletableFuture<T> callGlobal(
      @NotNull Plugin plugin, @NotNull Callable<T> task, @NotNull Executor executor) {
    return dispatch(executor, callback -> global(plugin, callback), task);
  }

  public static @NotNull CompletableFuture<Void> callEntity(
      @NotNull Plugin plugin, @NotNull Entity entity, @NotNull Runnable task) {
    return callEntity(
        plugin,
        entity,
        (Callable<Void>)
            () -> {
              task.run();
              return null;
            });
  }

  public static <T> @NotNull CompletableFuture<T> callEntity(
      @NotNull Plugin plugin, @NotNull Entity entity, @NotNull Callable<T> task) {
    return submit(
        (callback, fail) -> {
          var scheduled =
              Platforms.current().isPaper()
                  ? PaperPlatformScheduler.runEntity(
                      plugin,
                      entity,
                      callback,
                      () ->
                          ForkJoinPool.commonPool()
                              .execute(
                                  () ->
                                      fail.accept(
                                          new IllegalStateException("Entity scheduler retired"))))
                  : entity(plugin, entity, callback);
          if (scheduled == null) {
            fail.accept(new IllegalStateException("Entity scheduler retired"));
          }
          return scheduled;
        },
        task,
        AWAIT_TIMEOUT_MILLIS);
  }

  public static @NotNull CompletableFuture<Void> callAsync(
      @NotNull Plugin plugin, @NotNull Runnable task) {
    return callAsync(
        plugin,
        () -> {
          task.run();
          return null;
        });
  }

  public static <T> @NotNull CompletableFuture<T> callAsync(
      @NotNull Plugin plugin, @NotNull Supplier<T> task) {
    return callAsync(plugin, task, ForkJoinPool.commonPool());
  }

  public static <T> @NotNull CompletableFuture<T> callAsync(
      @NotNull Plugin plugin, @NotNull Supplier<T> task, @NotNull Executor executor) {
    return dispatch(executor, callback -> async(plugin, callback), task::get);
  }

  private static <T> CompletableFuture<T> dispatch(
      Executor executor, Function<Runnable, TaskHandle> schedule, Callable<T> task) {
    return submit(
        (callback, fail) -> {
          executor.execute(
              () -> {
                try {
                  schedule.apply(callback);
                } catch (RuntimeException error) {
                  fail.accept(error);
                }
              });
          return null;
        },
        task,
        AWAIT_TIMEOUT_MILLIS);
  }

  private static <T> CompletableFuture<T> submit(
      Function<Runnable, TaskHandle> schedule, Callable<T> task) {
    return submit((callback, fail) -> schedule.apply(callback), task, AWAIT_TIMEOUT_MILLIS);
  }

  // The deadline applies to queued work. Once the callback owns the task, its actual
  // outcome wins so callers cannot start rollback while a mutation is still running.
  static <T> CompletableFuture<T> submit(
      BiFunction<Runnable, Consumer<Throwable>, TaskHandle> schedule,
      Callable<T> task,
      long timeoutMillis) {
    return submit(schedule, task, timeoutMillis, new CompletableFuture<>());
  }

  private static <T> CompletableFuture<T> submit(
      BiFunction<Runnable, Consumer<Throwable>, TaskHandle> schedule,
      Callable<T> task,
      long timeoutMillis,
      CompletableFuture<T> result) {
    var claimed = new AtomicBoolean();
    var deadline = new CompletableFuture<Void>();
    Consumer<Throwable> fail =
        error -> {
          if (claimed.compareAndSet(false, true)) {
            result.completeExceptionally(error);
          }
        };
    deadline
        .orTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
        .exceptionally(
            error -> {
              fail.accept(error);
              return null;
            });
    result.whenComplete((value, error) -> deadline.complete(null));
    try {
      var scheduled =
          schedule.apply(
              () -> {
                if (!claimed.compareAndSet(false, true) || result.isDone()) {
                  return;
                }
                deadline.complete(null);
                try {
                  var value = task.call();
                  ForkJoinPool.commonPool().execute(() -> result.complete(value));
                } catch (Throwable error) {
                  ForkJoinPool.commonPool().execute(() -> result.completeExceptionally(error));
                }
              },
              fail);
      if (scheduled != null) {
        result.whenComplete(
            (value, error) -> {
              if (error != null) {
                scheduled.cancel();
              }
            });
      }
    } catch (RuntimeException error) {
      fail.accept(error);
    }
    return result;
  }
}
