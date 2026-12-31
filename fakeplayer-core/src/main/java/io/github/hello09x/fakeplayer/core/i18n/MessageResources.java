package io.github.hello09x.fakeplayer.core.i18n;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 消息资源的唯一解析入口。
 *
 * <p>语言代码、别名、资源文件名大小写和回退顺序都集中在这里，避免帮助命令、玩家语言覆盖和默认翻译各自拼资源路径。 devtools 的全局翻译器仍按 {@link #BUNDLE_PATH}
 * 自行加载，但至少基础路径也从这里取。
 */
public final class MessageResources {

  /** ResourceBundle 基础名（不含扩展名），供 devtools TranslationModule 使用。 */
  public static final String BUNDLE_PATH = "message/message";

  /** 英文基础资源，其他语言先加载它再覆盖。 */
  public static final String BASE_PATH = BUNDLE_PATH + ".properties";

  private static final String EXTENSION = ".properties";

  /** 内置语言代码；顺序决定 {@code /fp lang} 的补全顺序。 */
  private static final List<String> BUILT_IN =
      List.of(
          "en", "zh", "zh_cn", "zh_tw", "zh_hk", "ja", "pt_br", "ru", "pl", "es", "tr", "fr", "de");

  /** 语言代码到实际资源的映射；资源名大小写敏感，不能直接由小写代码拼出来。 */
  private static final Map<String, String> RESOURCE_NAMES =
      Map.ofEntries(
          Map.entry("en", BASE_PATH),
          Map.entry("zh", BUNDLE_PATH + "_zh" + EXTENSION),
          Map.entry("zh_cn", BUNDLE_PATH + "_zh" + EXTENSION),
          Map.entry("zh_tw", BUNDLE_PATH + "_zh_TW" + EXTENSION),
          Map.entry("zh_hk", BUNDLE_PATH + "_zh_HK" + EXTENSION),
          Map.entry("ja", BUNDLE_PATH + "_ja" + EXTENSION),
          Map.entry("pt_br", BUNDLE_PATH + "_pt_BR" + EXTENSION),
          Map.entry("ru", BUNDLE_PATH + "_ru" + EXTENSION),
          Map.entry("pl", BUNDLE_PATH + "_pl" + EXTENSION),
          Map.entry("es", BUNDLE_PATH + "_es" + EXTENSION),
          Map.entry("tr", BUNDLE_PATH + "_tr" + EXTENSION),
          Map.entry("fr", BUNDLE_PATH + "_fr" + EXTENSION),
          Map.entry("de", BUNDLE_PATH + "_de" + EXTENSION));

  private MessageResources() {}

  /** 内置语言代码，不可修改。 */
  public static @NotNull List<String> builtInCodes() {
    return BUILT_IN;
  }

  /** 把语言代码映射到资源路径；未知代码返回 {@code null}。大小写和 {@code -} / {@code _} 不敏感。 */
  public static @Nullable String resourceName(@NotNull String code) {
    return RESOURCE_NAMES.get(code.trim().replace('-', '_').toLowerCase(Locale.ROOT));
  }

  /** 把语言代码转成 {@link Locale}。 */
  public static @NotNull Locale toLocale(@NotNull String code) {
    return Locale.forLanguageTag(code.trim().replace('_', '-'));
  }

  /**
   * 按「基础 → 语言 → 地区」顺序返回需要加载的资源，越具体越靠后。
   *
   * <p>例如 {@code zh_TW} 得到 base、zh、zh_TW；{@code zh_CN} 得到 base、zh（别名与语言重复，去重）。
   */
  public static @NotNull List<String> fallbackPaths(@NotNull Locale locale) {
    var paths = new LinkedHashSet<String>();
    paths.add(BASE_PATH);

    var language = locale.getLanguage().toLowerCase(Locale.ROOT);
    add(paths, language);
    var country = locale.getCountry();
    if (!country.isBlank()) {
      add(paths, language + "_" + country.toLowerCase(Locale.ROOT));
    }
    return List.copyOf(paths);
  }

  /** 加载某个 Locale 的消息，后加载的资源覆盖先加载的资源。 */
  public static @NotNull Properties load(@NotNull ClassLoader loader, @NotNull Locale locale) {
    var props = new Properties();
    for (var path : fallbackPaths(locale)) {
      loadResource(loader, props, path);
    }
    return props;
  }

  /** 只加载英文基础消息。 */
  public static @NotNull Properties loadBase(@NotNull ClassLoader loader) {
    var props = new Properties();
    loadResource(loader, props, BASE_PATH);
    return props;
  }

  private static void add(@NotNull LinkedHashSet<String> paths, @Nullable String code) {
    if (code == null) {
      return;
    }
    var path = resourceName(code);
    if (path != null) {
      paths.add(path);
    }
  }

  private static void loadResource(
      @NotNull ClassLoader loader, @NotNull Properties props, @NotNull String path) {
    try (var in = loader.getResourceAsStream(path)) {
      if (in != null) {
        props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
      }
    } catch (Exception ignored) {
      // 缺失或不可读的资源由更通用的资源兜底
    }
  }
}
