package io.github.hello09x.fakeplayer.core.command;

import io.github.hello09x.fakeplayer.core.i18n.MessageResources;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.plugin.Plugin;

/** 按插件配置的语言解析帮助文案; 未翻译的键返回键本身。 */
final class CommandHelpLocalizer {

  private static final Map<String, Properties> CACHE = new ConcurrentHashMap<>();

  private final Locale locale;
  private final ClassLoader classLoader;

  CommandHelpLocalizer(Plugin plugin, Locale locale) {
    this.locale = locale;
    var pluginClassLoader = plugin.getClass().getClassLoader();
    this.classLoader =
        pluginClassLoader != null ? pluginClassLoader : ClassLoader.getSystemClassLoader();
  }

  private Properties loadProperties(Locale locale) {
    return CACHE.computeIfAbsent(
        locale.toLanguageTag(), key -> MessageResources.load(classLoader, locale));
  }

  private Properties baseProperties() {
    return MessageResources.loadBase(classLoader);
  }

  String translate(String key) {
    var props = loadProperties(locale);
    return props.getProperty(key, key);
  }

  /**
   * 是否是消息文件里的键。
   *
   * <p>帮助列表需要保留键而不是提前翻译成文本, 才能按每个玩家的语言渲染。
   */
  boolean isKey(String raw) {
    return raw != null
        && CACHE.computeIfAbsent("keys", ignored -> baseProperties()).containsKey(raw);
  }
}
