package io.github.hello09x.fakeplayer.core.platform;

import io.github.hello09x.fakeplayer.api.platform.PlatformScheduler;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.concurrent.TimeUnit;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Paper 及其上游分支 (Purpur / Leaf / Folia) 的调度实现。
 *
 * <p>行为与原 {@code Schedulers} 工具类一致: 使用 Folia 风格的全局/区域/实体/异步调度器, 非 Folia 的 Paper 会自动落到主线程。
 */
public final class PaperPlatformScheduler implements PlatformScheduler {

  @Override
  public @NotNull TaskHandle runGlobal(@NotNull Plugin plugin, @NotNull Runnable task) {
    return wrap(Bukkit.getGlobalRegionScheduler().run(plugin, $ -> task.run()));
  }

  @Override
  public @NotNull TaskHandle runGlobalLater(
      @NotNull Plugin plugin, long delayTicks, @NotNull Runnable task) {
    return wrap(
        Bukkit.getGlobalRegionScheduler()
            .runDelayed(plugin, $ -> task.run(), Math.max(1, delayTicks)));
  }

  @Override
  public @NotNull TaskHandle runGlobalTimer(
      @NotNull Plugin plugin, long initialDelayTicks, long periodTicks, @NotNull Runnable task) {
    return wrap(
        Bukkit.getGlobalRegionScheduler()
            .runAtFixedRate(
                plugin, $ -> task.run(), Math.max(1, initialDelayTicks), Math.max(1, periodTicks)));
  }

  @Override
  public @Nullable TaskHandle runEntity(
      @NotNull Plugin plugin, @NotNull Entity entity, @NotNull Runnable task) {
    return runEntity(plugin, entity, task, null);
  }

  public static @Nullable TaskHandle runEntity(
      @NotNull Plugin plugin,
      @NotNull Entity entity,
      @NotNull Runnable task,
      @Nullable Runnable retired) {
    var scheduled = entity.getScheduler().run(plugin, $ -> task.run(), retired);
    return scheduled == null ? null : wrap(scheduled);
  }

  @Override
  public @Nullable TaskHandle runEntityLater(
      @NotNull Plugin plugin, @NotNull Entity entity, long delayTicks, @NotNull Runnable task) {
    var scheduled =
        entity.getScheduler().runDelayed(plugin, $ -> task.run(), null, Math.max(1, delayTicks));
    return scheduled == null ? null : wrap(scheduled);
  }

  @Override
  public @Nullable TaskHandle runEntityTimer(
      @NotNull Plugin plugin,
      @NotNull Entity entity,
      long initialDelayTicks,
      long periodTicks,
      @NotNull Runnable task) {
    var scheduled =
        entity
            .getScheduler()
            .runAtFixedRate(
                plugin,
                $ -> task.run(),
                null,
                Math.max(1, initialDelayTicks),
                Math.max(1, periodTicks));
    return scheduled == null ? null : wrap(scheduled);
  }

  @Override
  public @NotNull TaskHandle runAt(
      @NotNull Plugin plugin, @NotNull Location location, @NotNull Runnable task) {
    return wrap(Bukkit.getRegionScheduler().run(plugin, location, $ -> task.run()));
  }

  public static void runAtNextTick(Plugin plugin, World world, int x, int z, Runnable task) {
    Bukkit.getRegionScheduler().runDelayed(plugin, world, x, z, ignored -> task.run(), 1);
  }

  @Override
  public @NotNull TaskHandle runAsync(@NotNull Plugin plugin, @NotNull Runnable task) {
    return wrap(Bukkit.getAsyncScheduler().runNow(plugin, $ -> task.run()));
  }

  @Override
  public @NotNull TaskHandle runAsyncLater(
      @NotNull Plugin plugin, long delayTicks, @NotNull Runnable task) {
    return wrap(
        Bukkit.getAsyncScheduler()
            .runDelayed(
                plugin, $ -> task.run(), Math.max(1, delayTicks) * 50L, TimeUnit.MILLISECONDS));
  }

  @Override
  public @NotNull TaskHandle runAsyncTimer(
      @NotNull Plugin plugin, long initialDelayTicks, long periodTicks, @NotNull Runnable task) {
    return wrap(
        Bukkit.getAsyncScheduler()
            .runAtFixedRate(
                plugin,
                $ -> task.run(),
                Math.max(1, initialDelayTicks) * 50L,
                Math.max(1, periodTicks) * 50L,
                TimeUnit.MILLISECONDS));
  }

  private static @NotNull TaskHandle wrap(@NotNull ScheduledTask task) {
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
