package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class ScriptParserTest {

  @Test
  void parsesAllowedCommandsAndSleeps() throws Exception {
    var actions =
        ScriptParser.parse(
            List.of(
                "\uFEFF# comment",
                "",
                "fp spawn Bot",
                "/fakeplayer say Bot hello  world",
                "sleep 20",
                "SLEEP 1s",
                "sleep 3t"));

    assertEquals(5, actions.size());
    var spawn = assertInstanceOf(ScriptParser.RunCommand.class, actions.get(0));
    assertEquals(3, spawn.lineNumber());
    assertEquals("fp spawn Bot", spawn.command());

    var say = assertInstanceOf(ScriptParser.RunCommand.class, actions.get(1));
    assertEquals(4, say.lineNumber());
    assertEquals("fakeplayer say Bot hello  world", say.command());

    assertEquals(20L, assertInstanceOf(ScriptParser.Sleep.class, actions.get(2)).ticks());
    assertEquals(20L, assertInstanceOf(ScriptParser.Sleep.class, actions.get(3)).ticks());
    assertEquals(3L, assertInstanceOf(ScriptParser.Sleep.class, actions.get(4)).ticks());
  }

  @Test
  void normalizesCommandAliasCase() throws Exception {
    var actions = ScriptParser.parse(List.of("FP spawn Bot"));

    var command = assertInstanceOf(ScriptParser.RunCommand.class, actions.get(0));
    assertEquals("fp spawn Bot", command.command());
  }

  @Test
  void rejectsOtherCommandsAsNonMcfunction() {
    var exception =
        assertThrows(
            ScriptParser.ScriptParseException.class,
            () -> ScriptParser.parse(List.of("# header", "", "say hello")));

    assertEquals(ScriptParser.ErrorType.NOT_MCFUNCTION, exception.type());
    assertEquals(3, exception.lineNumber());
    assertEquals("say", exception.argument());
  }

  @Test
  void rejectsInvalidSleepArguments() {
    for (var line : List.of("sleep", "sleep -1", "sleep abc", "sleep 1m", "sleep 1.5s")) {
      var exception =
          assertThrows(
              ScriptParser.ScriptParseException.class, () -> ScriptParser.parse(List.of(line)));

      assertEquals(ScriptParser.ErrorType.INVALID_SLEEP, exception.type(), line);
      assertEquals(1, exception.lineNumber(), line);
    }
  }
}
