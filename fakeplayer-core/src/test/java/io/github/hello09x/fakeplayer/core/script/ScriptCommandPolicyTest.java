package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScriptCommandPolicyTest {

  @Test
  void defaultPolicyKeepsScriptsStrictAndFpCmdOpen() {
    var policy = ScriptCommandPolicy.defaults();

    assertTrue(policy.isScriptLineAllowed("fp spawn Bot"));
    assertTrue(policy.isScriptLineAllowed("/fakeplayer say Bot hello"));
    assertFalse(policy.isScriptLineAllowed("fp cmd Bot say hi"));
    assertFalse(policy.isScriptLineAllowed("say hi"));
    assertFalse(policy.isScriptLineAllowed(""));
    assertTrue(policy.isFpCmdAllowed("say hi"));
    assertFalse(policy.isFpCmdAllowed(""));
  }

  @Test
  void longestMatchingPrefixWins() {
    var rules = new LinkedHashMap<String, Boolean>();
    rules.put("scoreboard", false);
    rules.put("scoreboard players", true);
    rules.put("scoreboard objectives", false);
    var policy = new ScriptCommandPolicy(true, false, rules, Map.of());

    assertTrue(policy.isScriptLineAllowed("scoreboard players set Bot score 1"));
    assertTrue(policy.isScriptLineAllowed("/SCOREBOARD PLAYERS set Bot score 1"));
    assertTrue(policy.isScriptLineAllowed("minecraft:scoreboard players set Bot score 1"));
    assertFalse(policy.isScriptLineAllowed("scoreboard objectives add foo dummy"));
    assertFalse(policy.isScriptLineAllowed("scoreboard"));
    assertFalse(policy.isScriptLineAllowed("say hi"));
  }

  @Test
  void moreSpecificDenyOverridesBroaderAllow() {
    var rules = new LinkedHashMap<String, Boolean>();
    rules.put("scoreboard", true);
    rules.put("scoreboard players", false);
    rules.put("scoreboard players set", true);
    var policy = new ScriptCommandPolicy(true, false, rules, Map.of());

    assertTrue(policy.isScriptLineAllowed("scoreboard objectives list"));
    assertFalse(policy.isScriptLineAllowed("scoreboard players get Bot score"));
    assertTrue(policy.isScriptLineAllowed("scoreboard players set Bot score 1"));
  }

  @Test
  void scriptFpCmdRequiresSwitchAndAllowedTarget() {
    var fpRules = new LinkedHashMap<String, Boolean>();
    fpRules.put("scoreboard", false);
    fpRules.put("scoreboard players", true);
    var allowed = new ScriptCommandPolicy(true, true, Map.of(), fpRules);

    assertTrue(allowed.isScriptLineAllowed("fp cmd Bot scoreboard players set @s score 1"));
    assertFalse(allowed.isScriptLineAllowed("fp cmd Bot scoreboard objectives add foo dummy"));
    assertTrue(allowed.isScriptLineAllowed("fakeplayer cmd Bot say hi"));
    assertTrue(allowed.isScriptLineAllowed("fp cmd Bot"));

    var scriptBlocked = new ScriptCommandPolicy(true, false, Map.of(), fpRules);
    assertFalse(scriptBlocked.isScriptLineAllowed("fp cmd Bot say hi"));
    assertTrue(scriptBlocked.isScriptLineAllowed("fp spawn Bot"));
  }

  @Test
  void fpCmdCanBeDisabledCompletely() {
    var policy = new ScriptCommandPolicy(false, true, Map.of(), Map.of());

    assertFalse(policy.isFpCmdEnabled());
    assertFalse(policy.isScriptLineAllowed("fp cmd Bot say hi"));
    assertTrue(policy.isScriptLineAllowed("fp spawn Bot"));
    assertTrue(policy.isScriptLineAllowed("fakeplayer list"));
  }

  @Test
  void fpCmdTargetPolicyMatchesAliasesAndPrefixes() {
    var fpRules = new LinkedHashMap<String, Boolean>();
    fpRules.put("execute", false);
    fpRules.put("execute as", true);
    fpRules.put("scoreboard", false);
    var policy = new ScriptCommandPolicy(true, true, Map.of(), fpRules);

    assertTrue(policy.isFpCmdAllowed("execute as @s run say hi"));
    assertTrue(policy.isFpCmdAllowed("minecraft:execute as @s run say hi"));
    assertFalse(policy.isFpCmdAllowed("execute run say hi"));
    assertFalse(policy.isFpCmdAllowed("scoreboard players list"));
    assertTrue(policy.isFpCmdAllowed("say hi"));
    assertFalse(policy.isFpCmdAllowed("   "));
  }
}
