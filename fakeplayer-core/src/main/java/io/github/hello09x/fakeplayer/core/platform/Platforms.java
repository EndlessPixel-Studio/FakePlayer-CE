package io.github.hello09x.fakeplayer.core.platform;

import io.github.hello09x.fakeplayer.api.platform.PlatformScheduler;
import io.github.hello09x.fakeplayer.api.platform.ServerPlatform;
import io.github.hello09x.fakeplayer.core.compat.profile.SkinCompat;
import org.jetbrains.annotations.NotNull;

/**
 * 平台兼容层入口: 根据当前服务端选择对应的 PaperAPI / SpigotAPI 实现。
 *
 * <p>实现类一律用<b>字符串类名</b>反射加载, 常量池里不出现任何 Paper 专属实现的类引用。这样在 Spigot 上加载本类时, 不会因解析 到 {@code
 * PaperPlatformScheduler}/{@code PaperSkinCompat} 而这些类又引用了 Paper-only 类型, 触发 {@code
 * NoClassDefFoundError}。
 */
public final class Platforms {

  private static final String PAPER_SCHEDULER =
      "io.github.hello09x.fakeplayer.core.platform.PaperPlatformScheduler";
  private static final String SPIGOT_SCHEDULER =
      "io.github.hello09x.fakeplayer.core.platform.SpigotPlatformScheduler";
  private static final String PAPER_SKIN =
      "io.github.hello09x.fakeplayer.core.compat.profile.PaperSkinCompat";
  private static final String SPIGOT_SKIN =
      "io.github.hello09x.fakeplayer.core.compat.profile.SpigotSkinCompat";

  private static final ServerPlatform PLATFORM = ServerPlatform.detect();
  private static final PlatformScheduler SCHEDULER =
      create(PlatformScheduler.class, PAPER_SCHEDULER, SPIGOT_SCHEDULER);
  private static final SkinCompat SKIN_COMPAT = create(SkinCompat.class, PAPER_SKIN, SPIGOT_SKIN);

  private Platforms() {}

  /**
   * @return 当前服务端平台
   */
  public static @NotNull ServerPlatform current() {
    return PLATFORM;
  }

  /**
   * @return 当前平台的调度器实现
   */
  public static @NotNull PlatformScheduler scheduler() {
    return SCHEDULER;
  }

  /**
   * @return 当前平台的皮肤兼容实现
   */
  public static @NotNull SkinCompat skinCompat() {
    return SKIN_COMPAT;
  }

  private static <T> @NotNull T create(
      @NotNull Class<T> api, @NotNull String paperClass, @NotNull String spigotClass) {
    var className = PLATFORM.isPaper() ? paperClass : spigotClass;
    try {
      var loaded = Class.forName(className, true, Platforms.class.getClassLoader());
      return api.cast(loaded.getDeclaredConstructor().newInstance());
    } catch (ReflectiveOperationException e) {
      throw new ExceptionInInitializerError("Failed to create platform impl " + className);
    }
  }
}
