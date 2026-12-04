package io.github.hello09x.fakeplayer.core.util;

import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 跨平台的调度门面。
 *
 * <p>真正的调度由 {@link io.github.hello09x.fakeplayer.core.platform.Platforms#scheduler()} 提供的平台实现完成:
 * Paper 及其上游分支 (含 Folia) 使用 PaperAPI 的全局/区域/实体/异步调度器, Spigot 使用 Bukkit 调度器。本类只保留平台中立的阻塞帮助方法。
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
  private static final long AWAIT_TIMEOUT_MILLIS = 30_000L;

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

  /** 在指定坐标所属的区域线程执行并阻塞等待结果（区块级实体操作必须在此进行）。 */
  public static <T> @NotNull CompletableFuture<T> callAt(
      @NotNull Plugin plugin, @NotNull Location location, @NotNull Callable<T> task) {
    return CompletableFuture.supplyAsync(
        () -> {
          var blocker = Thread.currentThread();
          var done = new AtomicBoolean();
          var exception = new AtomicReference<Throwable>();
          var value = new AtomicReference<T>();
          Platforms.scheduler()
              .runAt(
                  plugin,
                  location,
                  () -> {
                    try {
                      value.set(task.call());
                    } catch (Throwable e) {
                      exception.set(e);
                    } finally {
                      done.set(true);
                      LockSupport.unpark(blocker);
                    }
                  });
          awaitCompletion(done);
          if (exception.get() != null) {
            throw new CompletionException(exception.get());
          }
          return value.get();
        });
  }

  // ---------------------------------------------------------------------- async

  public static @NotNull TaskHandle async(@NotNull Plugin plugin, @NotNull Runnable task) {
    return Platforms.scheduler().runAsync(plugin, task);
  }

  public static @NotNull TaskHandle asyncLater(
      @NotNull Plugin plugin, long delayTicks, @NotNull Runnable task) {
    return Platforms.scheduler().runAsyncLater(plugin, delayTicks, task);
  }

  public static @NotNull TaskHandle asyncTimer(
      @NotNull Plugin plugin, long initialDelayTicks, long periodTicks, @NotNull Runnable task) {
    return Platforms.scheduler().runAsyncTimer(plugin, initialDelayTicks, periodTicks, task);
  }

  // ------------------------------------------------------- blocking call helpers
  // 语义等价于 devtools 的 SchedulerUtils: 在目标线程执行并阻塞等待结果, 返回 CompletableFuture。
  // blocker 由闭包捕获调用线程, 由被调度的任务在 finally 中 unpark。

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
    return CompletableFuture.supplyAsync(
        () -> {
          var blocker = Thread.currentThread();
          var done = new AtomicBoolean();
          var exception = new AtomicReference<Throwable>();
          var value = new AtomicReference<T>();
          Platforms.scheduler()
              .runGlobal(
                  plugin,
                  () -> {
                    try {
                      value.set(task.call());
                    } catch (Throwable e) {
                      exception.set(e);
                    } finally {
                      done.set(true);
                      LockSupport.unpark(blocker);
                    }
                  });
          awaitCompletion(done);
          if (exception.get() != null) {
            throw new CompletionException(exception.get());
          }
          return value.get();
        },
        executor);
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
    return CompletableFuture.supplyAsync(
        () -> {
          var blocker = Thread.currentThread();
          var done = new AtomicBoolean();
          var exception = new AtomicReference<Throwable>();
          var value = new AtomicReference<T>();
          var scheduled =
              Platforms.scheduler()
                  .runEntity(
                      plugin,
                      entity,
                      () -> {
                        try {
                          value.set(task.call());
                        } catch (Throwable e) {
                          exception.set(e);
                        } finally {
                          done.set(true);
                          LockSupport.unpark(blocker);
                        }
                      });
          if (scheduled != null) {
            awaitCompletion(done);
          }
          if (exception.get() != null) {
            throw new CompletionException(exception.get());
          }
          return value.get();
        });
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
    return CompletableFuture.supplyAsync(
        () -> {
          var blocker = Thread.currentThread();
          var done = new AtomicBoolean();
          var exception = new AtomicReference<Throwable>();
          var value = new AtomicReference<T>();
          Platforms.scheduler()
              .runAsync(
                  plugin,
                  () -> {
                    try {
                      value.set(task.get());
                    } catch (Throwable e) {
                      exception.set(e);
                    } finally {
                      done.set(true);
                      LockSupport.unpark(blocker);
                    }
                  });
          awaitCompletion(done);
          if (exception.get() != null) {
            throw new CompletionException(exception.get());
          }
          return value.get();
        },
        executor);
  }

  /**
   * 等待被调度的任务执行完毕, 超时后抛异常而不是永久挂起。
   *
   * <p>{@code park()} 会被虚假唤醒, 也会在任务永远不执行时一直等下去, 所以这里用带超时的循环 + 完成标记。
   *
   * @param done 任务执行完成标记
   */
  private static void awaitCompletion(@NotNull AtomicBoolean done) {
    var deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(AWAIT_TIMEOUT_MILLIS);
    while (!done.get()) {
      var remaining = deadline - System.nanoTime();
      if (remaining <= 0) {
        throw new IllegalStateException(
            "Timed out after " + AWAIT_TIMEOUT_MILLIS + "ms waiting for the scheduled task");
      }
      LockSupport.parkNanos(remaining);
    }
  }
}
