package io.github.hello09x.fakeplayer.api.platform;

/** 平台中立的任务句柄, 屏蔽 Paper 的 {@code ScheduledTask} 与 Spigot 的 {@code BukkitTask} 差异。 */
public interface TaskHandle {

  /** 取消任务; 重复调用应当安全。 */
  void cancel();

  /**
   * @return 任务是否已取消
   */
  boolean isCancelled();
}
