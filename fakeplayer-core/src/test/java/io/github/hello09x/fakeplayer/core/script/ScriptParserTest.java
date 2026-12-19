package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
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
  void policyAllowsConfiguredExternalCommandsAndFpCmd() throws Exception {
    var policy =
        new ScriptCommandPolicy(
            true, true, Map.of("scoreboard players", true), Map.of("say", true));
    var actions =
        ScriptParser.parse(
            List.of(
                "scoreboard players set Bot score 1",
                "fp cmd Bot say hi",
                "fakeplayer list",
                "sleep 1s"),
            policy);

    assertEquals(4, actions.size());
    var scoreboard = assertInstanceOf(ScriptParser.RunCommand.class, actions.get(0));
    assertEquals(1, scoreboard.lineNumber());
    assertEquals("scoreboard players set Bot score 1", scoreboard.command());
    var cmd = assertInstanceOf(ScriptParser.RunCommand.class, actions.get(1));
    assertEquals("fp cmd Bot say hi", cmd.command());
    assertEquals(20L, assertInstanceOf(ScriptParser.Sleep.class, actions.get(3)).ticks());
  }

  @Test
  void policyRejectsDisabledCommandsBeforeExecution() {
    var exception =
        assertThrows(
            ScriptParser.ScriptParseException.class,
            () ->
                ScriptParser.parse(
                    List.of("# header", "say hello"), ScriptCommandPolicy.defaults()));

    assertEquals(ScriptParser.ErrorType.COMMAND_DISABLED, exception.type());
    assertEquals(2, exception.lineNumber());
    assertEquals("say", exception.argument());
  }

  @Test
  void policyRejectsFpCmdWhenDisabledOrTargetBlocked() {
    var blocked = new ScriptCommandPolicy(true, true, Map.of(), Map.of("scoreboard", false));
    var targetException =
        assertThrows(
            ScriptParser.ScriptParseException.class,
            () -> ScriptParser.parse(List.of("fp cmd Bot scoreboard players list"), blocked));
    assertEquals(ScriptParser.ErrorType.COMMAND_DISABLED, targetException.type());
    assertEquals("fp cmd", targetException.argument());

    var locked = new ScriptCommandPolicy(true, false, Map.of(), Map.of());
    var switchException =
        assertThrows(
            ScriptParser.ScriptParseException.class,
            () -> ScriptParser.parse(List.of("fakeplayer cmd Bot say hi"), locked));
    assertEquals(ScriptParser.ErrorType.COMMAND_DISABLED, switchException.type());
    assertEquals("fakeplayer cmd", switchException.argument());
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
