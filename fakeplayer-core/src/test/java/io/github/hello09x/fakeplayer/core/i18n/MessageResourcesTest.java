package io.github.hello09x.fakeplayer.core.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class MessageResourcesTest {

  @Test
  void fallbackPathsGoFromBaseToMostSpecific() {
    assertEquals(
        List.of(
            MessageResources.BASE_PATH,
            "message/message_zh.properties",
            "message/message_zh_TW.properties"),
        MessageResources.fallbackPaths(Locale.TAIWAN));
    assertEquals(
        List.of(MessageResources.BASE_PATH, "message/message_zh.properties"),
        MessageResources.fallbackPaths(Locale.CHINA));
    assertEquals(
        List.of(MessageResources.BASE_PATH, "message/message_ja.properties"),
        MessageResources.fallbackPaths(Locale.JAPAN));
    assertEquals(
        List.of(MessageResources.BASE_PATH, "message/message_pt_BR.properties"),
        MessageResources.fallbackPaths(Locale.forLanguageTag("pt-BR")));
    assertEquals(
        List.of(MessageResources.BASE_PATH, "message/message_de.properties"),
        MessageResources.fallbackPaths(Locale.GERMANY));
    assertEquals(
        List.of(MessageResources.BASE_PATH, "message/message_ru.properties"),
        MessageResources.fallbackPaths(Locale.forLanguageTag("ru-RU")));
    assertEquals(
        List.of(MessageResources.BASE_PATH, "message/message_pl.properties"),
        MessageResources.fallbackPaths(Locale.forLanguageTag("pl")));
    assertEquals(
        List.of(MessageResources.BASE_PATH, "message/message_es.properties"),
        MessageResources.fallbackPaths(Locale.forLanguageTag("es-ES")));
    assertEquals(
        List.of(MessageResources.BASE_PATH, "message/message_tr.properties"),
        MessageResources.fallbackPaths(Locale.forLanguageTag("tr-TR")));
    assertEquals(
        List.of(MessageResources.BASE_PATH, "message/message_fr.properties"),
        MessageResources.fallbackPaths(Locale.forLanguageTag("fr-FR")));
  }

  @Test
  void resourceNamesAreCaseInsensitiveAndAliasAware() {
    assertEquals(MessageResources.resourceName("zh_tw"), MessageResources.resourceName("ZH-TW"));
    assertEquals(MessageResources.resourceName("zh"), MessageResources.resourceName("zh_cn"));
    assertEquals(MessageResources.resourceName("pt_br"), MessageResources.resourceName("PT-BR"));
    for (var code : List.of("ru", "pl", "es", "tr", "fr", "de")) {
      assertEquals("message/message_" + code + ".properties", MessageResources.resourceName(code));
      assertEquals(
          MessageResources.resourceName(code), MessageResources.resourceName(code.toUpperCase()));
    }
    assertEquals(MessageResources.resourceName("de"), MessageResources.resourceName("DE"));
    assertNull(MessageResources.resourceName("ko"));
  }

  @Test
  void toLocaleTreatsUnderscoreAndHyphenTheSame() {
    assertEquals(Locale.TAIWAN, MessageResources.toLocale("zh_tw"));
    assertEquals(Locale.TAIWAN, MessageResources.toLocale("zh-TW"));
  }

  @Test
  void loadLetsSpecificLocaleOverrideBase() {
    var props = MessageResources.load(getClass().getClassLoader(), Locale.TAIWAN);
    assertNotEquals("attacking", props.getProperty("fakeplayer.action.attack"));

    var ptBr =
        MessageResources.load(getClass().getClassLoader(), MessageResources.toLocale("pt_br"));
    assertNotEquals("attacking", ptBr.getProperty("fakeplayer.action.attack"));
    var base = MessageResources.loadBase(getClass().getClassLoader());
    assertEquals(base.size(), ptBr.size());
    for (var code : List.of("ru", "pl", "es", "tr", "fr", "de")) {
      var localized =
          MessageResources.load(getClass().getClassLoader(), MessageResources.toLocale(code));
      assertNotEquals("attacking", localized.getProperty("fakeplayer.action.attack"));
      assertEquals(base.size(), localized.size(), "key count mismatch for locale " + code);
      assertEquals(
          base.stringPropertyNames(),
          localized.stringPropertyNames(),
          "key set mismatch for locale " + code);
    }
    assertEquals("attacking", base.getProperty("fakeplayer.action.attack"));
    assertTrue(base.size() > 100);
    assertFalse(base.isEmpty());
  }
}
