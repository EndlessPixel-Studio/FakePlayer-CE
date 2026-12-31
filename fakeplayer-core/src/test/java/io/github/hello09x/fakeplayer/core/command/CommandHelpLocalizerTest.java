package io.github.hello09x.fakeplayer.core.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.Locale;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class CommandHelpLocalizerTest {

  private static CommandHelpLocalizer localizer(Locale locale) {
    // plugin.getClass().getClassLoader() resolves to the test classpath, which contains
    // the message/*.properties resources from src/main/resources.
    return new CommandHelpLocalizer(mock(Plugin.class), locale);
  }

  @Test
  void loadsChineseTranslationOverBase() {
    var localizer = localizer(Locale.CHINA);
    // Before the fix the base (English) bundle was loaded last and overwrote every
    // translation, so this returned "attacking" instead of the Chinese text.
    assertEquals("攻击", localizer.translate("fakeplayer.action.attack"));
  }

  @Test
  void loadsJapaneseTranslationOverBase() {
    var localizer = localizer(Locale.JAPAN);
    assertEquals("攻撃中", localizer.translate("fakeplayer.action.attack"));
  }

  @Test
  void loadsGermanTranslationOverBase() {
    var localizer = localizer(Locale.GERMANY);
    assertEquals("greift an", localizer.translate("fakeplayer.action.attack"));
  }

  @Test
  void fallsBackToBaseForUnsupportedLocale() {
    var localizer = localizer(Locale.KOREA);
    assertEquals("attacking", localizer.translate("fakeplayer.action.attack"));
  }

  @Test
  void unknownKeyReturnsItself() {
    assertEquals("unknown.key", localizer(Locale.CHINA).translate("unknown.key"));
  }

  @Test
  void isKeyRecognizesBundleKey() {
    assertTrue(localizer(Locale.CHINA).isKey("fakeplayer.action.attack"));
  }
}
