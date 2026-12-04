package io.github.hello09x.fakeplayer.core.platform;

import io.github.hello09x.fakeplayer.api.platform.PlatformScheduler;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 原版 Spigot 的调度实现。
 *
 * <p>Spigot 没有 Folia 的全局/区域/实体调度器, 全部映射到 Bukkit 调度器: 主线程任务用 {@code Bukkit.getScheduler().runTask*},
 * 异步任务用 {@code runTaskAsynchronously*}。{@code callAt}/{@code callEntity} 等阻塞读取因此也落在主线程 (与 Spigot
 * 单线程世界模型一致)。
 */
public final class SpigotPlatformScheduler implements PlatformScheduler {

  @Override
  public @NotNull TaskHandle runGlobal(@NotNull Plugin plugin, @NotNull Runnable task) {
    return wrap(Bukkit.getScheduler().runTask(plugin, task));
  }

  @Override
  public @NotNull TaskHandle runGlobalLater(
      @NotNull Plugin plugin, long delayTicks, @NotNull Runnable task) {
    return wrap(Bukkit.getScheduler().runTaskLater(plugin, task, Math.max(1, delayTicks)));
  }

  @Override
  public @NotNull TaskHandle runGlobalTimer(
      @NotNull Plugin plugin, long initialDelayTicks, long periodTicks, @NotNull Runnable task) {
    return wrap(
        Bukkit.getScheduler()
            .runTaskTimer(plugin, task, Math.max(1, initialDelayTicks), Math.max(1, periodTicks)));
  }

  @Override
  public @Nullable TaskHandle runEntity(
      @NotNull Plugin plugin, @NotNull Entity entity, @NotNull Runnable task) {
    if (!entity.isValid()) {
      return null;
    }
    return wrap(Bukkit.getScheduler().runTask(plugin, task));
  }

  @Override
  public @Nullable TaskHandle runEntityLater(
      @NotNull Plugin plugin, @NotNull Entity entity, long delayTicks, @NotNull Runnable task) {
    if (!entity.isValid()) {
      return null;
    }
    return wrap(Bukkit.getScheduler().runTaskLater(plugin, task, Math.max(1, delayTicks)));
  }

  @Override
  public @Nullable TaskHandle runEntityTimer(
      @NotNull Plugin plugin,
      @NotNull Entity entity,
      long initialDelayTicks,
      long periodTicks,
      @NotNull Runnable task) {
    if (!entity.isValid()) {
      return null;
    }
    return wrap(
        Bukkit.getScheduler()
            .runTaskTimer(plugin, task, Math.max(1, initialDelayTicks), Math.max(1, periodTicks)));
  }

  @Override
  public @NotNull TaskHandle runAt(
      @NotNull Plugin plugin, @NotNull Location location, @NotNull Runnable task) {
    return wrap(Bukkit.getScheduler().runTask(plugin, task));
  }

  @Override
  public @NotNull TaskHandle runAsync(@NotNull Plugin plugin, @NotNull Runnable task) {
    return wrap(Bukkit.getScheduler().runTaskAsynchronously(plugin, task));
  }

  @Override
  public @NotNull TaskHandle runAsyncLater(
      @NotNull Plugin plugin, long delayTicks, @NotNull Runnable task) {
    return wrap(
        Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, task, Math.max(1, delayTicks)));
  }

  @Override
  public @NotNull TaskHandle runAsyncTimer(
      @NotNull Plugin plugin, long initialDelayTicks, long periodTicks, @NotNull Runnable task) {
    return wrap(
        Bukkit.getScheduler()
            .runTaskTimerAsynchronously(
                plugin, task, Math.max(1, initialDelayTicks), Math.max(1, periodTicks)));
  }

  private static @NotNull TaskHandle wrap(@NotNull BukkitTask task) {
    return new TaskHandle() {
      @Override
      public void cancel() {
        task.cancel();
      }

      @Override
      public boolean isCancelled() {
        return task.isCancelled();
      }
    };
  }
}
