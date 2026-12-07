package io.github.hello09x.fakeplayer.core.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.Locale;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class HelpPageRendererTest {

  private static CommandHelpLocalizer localizer() {
    return new CommandHelpLocalizer(mock(Plugin.class), Locale.ENGLISH);
  }

  @Test
  void generatedHelpTextIsNotAUsageKey() {
    // 自动生成的 help 子命令短描述 = translate("fakeplayer.command.help.description") = "Show command help"
    var generated = localizer().translate("fakeplayer.command.help.description");
    assertEquals("Show command help", generated);
    assertFalse(HelpPageRenderer.isUsageKey(generated, localizer()));
  }

  @Test
  void handWrittenHelpKeyIsAUsageKey() {
    // 手写 help 子命令的短描述是消息文件里的键
    assertTrue(HelpPageRenderer.isUsageKey("fakeplayer.command.say.help", localizer()));
    assertTrue(HelpPageRenderer.isUsageKey("fakeplayer.command.config.help", localizer()));
  }

  @Test
  void nullAndPlainTextAreNotUsageKeys() {
    assertFalse(HelpPageRenderer.isUsageKey(null, localizer()));
    assertFalse(HelpPageRenderer.isUsageKey("Show command help", localizer()));
  }
}
