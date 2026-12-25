package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ScriptManagerTest {

  @Test
  void detectsDirectAndIndirectScriptRunnerCommands() {
    assertTrue(ScriptManager.isScriptRunnerCommand("fp script run self"));
    assertTrue(ScriptManager.isScriptRunnerCommand("/fakeplayer script run self"));
    assertTrue(ScriptManager.isScriptRunnerCommand("fp cmd Bot fp script run self"));
    assertTrue(ScriptManager.isScriptRunnerCommand("fp cmd Bot fakeplayer script run self"));
    assertFalse(ScriptManager.isScriptRunnerCommand("fp script list"));
    assertFalse(ScriptManager.isScriptRunnerCommand("fp spawn Bot"));
    assertFalse(ScriptManager.isScriptRunnerCommand("fp cmd Bot say hi"));
  }
}
