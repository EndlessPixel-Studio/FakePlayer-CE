package io.github.hello09x.fakeplayer.api.platform;

import org.jetbrains.annotations.NotNull;

/**
 * 服务端平台。
 *
 * <p>本项目始终以 PaperAPI 为编译目标, Paper 及其上游分支 (Purpur / Leaf / Folia 等) 走 {@link #PAPER} 分支, 直接调用
 * PaperAPI; 原版 Spigot 缺少这些类, 走 {@link #SPIGOT} 分支, 由单独的兼容层用 Bukkit API 实现。
 *
 * <p>检测只看 Paper 独有的调度类是否存在: Folia 同样包含它, 因此会被归入 {@link #PAPER}。
 */
public enum ServerPlatform {
  PAPER,
  SPIGOT;

  private static final String PAPER_SCHEDULER_CLASS =
      "io.papermc.paper.threadedregions.scheduler.ScheduledTask";

  /** 缓存检测结果, 避免每次调度都做一次 {@code Class.forName}。 */
  private static volatile ServerPlatform current;

  /**
   * @return 当前服务端平台
   */
  public static @NotNull ServerPlatform detect() {
    var cached = current;
    if (cached != null) {
      return cached;
    }
    synchronized (ServerPlatform.class) {
      if (current == null) {
        current = isClassPresent(PAPER_SCHEDULER_CLASS) ? PAPER : SPIGOT;
      }
      return current;
    }
  }

  /**
   * @return 是否为 Paper 及其上游分支 (含 Folia)
   */
  public boolean isPaper() {
    return this == PAPER;
  }

  /**
   * @return 是否为原版 Spigot
   */
  public boolean isSpigot() {
    return this == SPIGOT;
  }

  private static boolean isClassPresent(@NotNull String name) {
    try {
      Class.forName(name, false, ServerPlatform.class.getClassLoader());
      return true;
    } catch (ClassNotFoundException | LinkageError e) {
      return false;
    }
  }
}
