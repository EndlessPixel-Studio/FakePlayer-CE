package io.github.hello09x.fakeplayer.api.platform;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 平台中立的调度接口。
 *
 * <p>Paper 及其上游分支 (含 Folia) 的实现直接委托给 PaperAPI 的全局/区域/实体/异步调度器; Spigot 实现则使用 Bukkit 调度器 (单线程 +
 * 异步)。上层代码只依赖本接口, 不引用任何 Paper 专属类。
 *
 * <p>这里只暴露「调度原语」: 阻塞式的 {@code call*} 帮助方法保留在 core 的 {@code Schedulers} 门面里, 用这些原语实现。
 */
public interface PlatformScheduler {

  // ------------------------------------------------------------------ global

  @NotNull
  TaskHandle runGlobal(@NotNull Plugin plugin, @NotNull Runnable task);

  @NotNull
  TaskHandle runGlobalLater(@NotNull Plugin plugin, long delayTicks, @NotNull Runnable task);

  @NotNull
  TaskHandle runGlobalTimer(
      @NotNull Plugin plugin, long initialDelayTicks, long periodTicks, @NotNull Runnable task);

  // ------------------------------------------------------------------- entity

  /**
   * @return 调度成功返回句柄; 实体已失效时返回 {@code null}
   */
  @Nullable
  TaskHandle runEntity(@NotNull Plugin plugin, @NotNull Entity entity, @NotNull Runnable task);

  @Nullable
  TaskHandle runEntityLater(
      @NotNull Plugin plugin, @NotNull Entity entity, long delayTicks, @NotNull Runnable task);

  @Nullable
  TaskHandle runEntityTimer(
      @NotNull Plugin plugin,
      @NotNull Entity entity,
      long initialDelayTicks,
      long periodTicks,
      @NotNull Runnable task);

  // -------------------------------------------------------------------- region

  /** 在指定坐标所属区域执行 (Spigot 上即主线程)。 */
  @NotNull
  TaskHandle runAt(@NotNull Plugin plugin, @NotNull Location location, @NotNull Runnable task);

  // --------------------------------------------------------------------- async

  @NotNull
  TaskHandle runAsync(@NotNull Plugin plugin, @NotNull Runnable task);

  @NotNull
  TaskHandle runAsyncLater(@NotNull Plugin plugin, long delayTicks, @NotNull Runnable task);

  @NotNull
  TaskHandle runAsyncTimer(
      @NotNull Plugin plugin, long initialDelayTicks, long periodTicks, @NotNull Runnable task);
}
