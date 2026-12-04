package io.github.hello09x.fakeplayer.core.platform;

import com.google.inject.Injector;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatListener;
import io.github.hello09x.fakeplayer.api.platform.ServerPlatform;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerReplenishManager;
import java.lang.reflect.Constructor;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.jetbrains.annotations.NotNull;

/**
 * 平台相关的事件监听器注册入口。
 *
 * <p>不同平台对同一功能使用不同的事件类型 (如聊天: Paper 的 {@code AsyncChatEvent} vs Spigot 的 {@code
 * AsyncPlayerChatEvent})。监听器实现按平台拆分, 这里用<b>字符串类名</b>反射加载, 保证 {@code Main} 及本类常量池都不出现 Paper-only
 * 监听器类的引用 —— 否则 Spigot 上加载本类时会连带解析这些类并抛 {@code NoClassDefFoundError}。
 */
public final class PlatformListeners {

  private static final String PAPER_CHAT =
      "io.github.endlesspixel.fakeplayer.core.aichat.PaperAiChatListener";
  private static final String SPIGOT_CHAT =
      "io.github.endlesspixel.fakeplayer.core.aichat.SpigotAiChatListener";
  private static final String PAPER_PROJECTILE =
      "io.github.hello09x.fakeplayer.core.manager.PaperProjectileReplenishListener";

  private PlatformListeners() {}

  /**
   * 按当前平台注册功能专属监听器。
   *
   * <p>项目原有的通用监听器仍由 {@code Main} 正常注册, 这里只注册依赖平台事件类型的那几个。
   */
  public static void register(@NotNull Plugin plugin, @NotNull Injector injector) {
    PluginManager pm = plugin.getServer().getPluginManager();
    var chat = injector.getInstance(AiChatListener.class);
    var replenish = injector.getInstance(FakeplayerReplenishManager.class);

    if (ServerPlatform.detect().isPaper()) {
      registerOne(pm, plugin, PAPER_CHAT, chat);
      registerOne(pm, plugin, PAPER_PROJECTILE, replenish);
    } else {
      registerOne(pm, plugin, SPIGOT_CHAT, chat);
      // Spigot 无 PlayerLaunchProjectileEvent; 投掷物补货由 FakeplayerReplenishManager 已有的
      // PlayerInteractEvent 路径覆盖, 无需额外注册。
    }
  }

  private static void registerOne(
      @NotNull PluginManager pm,
      @NotNull Plugin plugin,
      @NotNull String className,
      @NotNull Object delegate) {
    try {
      var cls = Class.forName(className, true, PlatformListeners.class.getClassLoader());
      Constructor<?> constructor = null;
      for (var candidate : cls.getConstructors()) {
        if (candidate.getParameterCount() == 1) {
          constructor = candidate;
          break;
        }
      }
      if (constructor == null) {
        throw new NoSuchMethodException("single-argument constructor");
      }
      pm.registerEvents((Listener) constructor.newInstance(delegate), plugin);
    } catch (ReflectiveOperationException e) {
      throw new ExceptionInInitializerError("Failed to register platform listener " + className);
    }
  }
}
