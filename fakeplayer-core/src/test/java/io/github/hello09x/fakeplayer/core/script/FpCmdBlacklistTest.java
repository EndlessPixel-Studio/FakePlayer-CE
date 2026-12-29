package io.github.hello09x.fakeplayer.core.script;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FpCmdBlacklistTest {

  @TempDir Path tempDir;

  private Object previousMain;

  @BeforeEach
  void setUp() throws Exception {
    var main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("FpCmdBlacklistTest"));
    when(main.getDataFolder()).thenReturn(tempDir.toFile());
    when(main.getResource("script.yml"))
        .thenAnswer(inv -> getClass().getResourceAsStream("/script.yml"));
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    previousMain = field.get(null);
    field.set(null, main);
  }

  @AfterEach
  void tearDown() throws Exception {
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    field.set(null, previousMain);
  }

  @Test
  void exactAndWildcardFakePlayerMatchingIsCaseInsensitiveAndLiteralSafe() {
    var blacklist =
        new FpCmdBlacklist(List.of("ProtectedDummy", "Bot_*", "Guard?", "Bot(1)"), Map.of());

    assertFalse(blacklist.isEmpty());
    assertTrue(blacklist.isFakePlayerBanned("protecteddummy"));
    assertTrue(blacklist.isFakePlayerBanned("PROTECTEDDUMMY"));
    assertTrue(blacklist.isFakePlayerBanned("Bot_01"));
    assertTrue(blacklist.isFakePlayerBanned("bot_"));
    assertTrue(blacklist.isFakePlayerBanned("BOT_ALPHA_2"));
    assertTrue(blacklist.isFakePlayerBanned("guard7"));
    assertFalse(blacklist.isFakePlayerBanned("guard77"));
    assertFalse(blacklist.isFakePlayerBanned("guard"));
    assertTrue(blacklist.isFakePlayerBanned("Bot(1)"));
    assertFalse(blacklist.isFakePlayerBanned("Bot1"));
    assertFalse(blacklist.isFakePlayerBanned("Other"));
    assertFalse(blacklist.isFakePlayerBanned(""));
    assertFalse(blacklist.isFakePlayerBanned(null));
    assertFalse(blacklist.isCommandBanned("Bot_01", "gamemode creative"));
  }

  @Test
  void perPlayerCommandPrefixesComposeWithGlobalStarRule() {
    var rules = new LinkedHashMap<String, List<String>>();
    rules.put("Bot_*", List.of("gamemode creative", "/tp", "minecraft:op"));
    rules.put("*", List.of("stop", "whitelist add"));
    var blacklist = new FpCmdBlacklist(List.of(), rules);

    assertTrue(blacklist.isCommandBanned("Bot_1", "gamemode creative"));
    assertTrue(blacklist.isCommandBanned("BOT_2", "/GAMEMODE   creative  now"));
    assertFalse(blacklist.isCommandBanned("Bot_1", "gamemode survival"));
    assertTrue(blacklist.isCommandBanned("Bot_1", "tp 0 64 0"));
    assertTrue(blacklist.isCommandBanned("Bot_1", "minecraft:op Steve"));
    assertFalse(blacklist.isCommandBanned("Steve", "gamemode creative"));
    assertTrue(blacklist.isCommandBanned("Steve", "stop"));
    assertTrue(blacklist.isCommandBanned("Bot_1", "stop"));
    assertTrue(blacklist.isCommandBanned("Steve", "whitelist add Alex"));
    assertFalse(blacklist.isCommandBanned("Steve", "whitelist off"));
    assertFalse(blacklist.isCommandBanned("Steve", "   "));
    assertFalse(blacklist.isCommandBanned(null, "stop"));

    assertTrue(FpCmdBlacklist.EMPTY.isEmpty());
    assertFalse(FpCmdBlacklist.EMPTY.isFakePlayerBanned("Bot_1"));
    assertFalse(FpCmdBlacklist.EMPTY.isCommandBanned("Bot_1", "stop"));
  }

  @Test
  void scriptPolicyAndParserRejectBlacklistedFpCmdBeforeExecution() {
    var rules = Map.of("Bot_*", List.of("gamemode creative"));
    var blacklist = new FpCmdBlacklist(List.of("ProtectedDummy"), rules);
    var policy = new ScriptCommandPolicy(true, true, Map.of(), Map.of(), blacklist);

    assertFalse(policy.isScriptLineAllowed("fp cmd ProtectedDummy say hi"));
    assertFalse(policy.isScriptLineAllowed("fakeplayer cmd protecteddummy say hi"));
    assertFalse(policy.isScriptLineAllowed("fp cmd Bot_1 gamemode creative"));
    assertTrue(policy.isScriptLineAllowed("fp cmd Bot_1 gamemode survival"));
    assertTrue(policy.isScriptLineAllowed("fp cmd Steve gamemode creative"));
    assertTrue(policy.isScriptLineAllowed("fp cmd"));
    assertTrue(policy.isScriptLineAllowed("fp cmd Bot_1"));
    assertFalse(policy.isScriptLineAllowed("fp cmd ProtectedDummy"));

    var ex =
        assertThrows(
            ScriptParser.ScriptParseException.class,
            () ->
                ScriptParser.parse(
                    List.of("fp cmd Bot_1 gamemode creative", "fp spawn Bot_2"), policy));
    assertEquals(ScriptParser.ErrorType.COMMAND_DISABLED, ex.type());
    assertEquals(1, ex.lineNumber());

    var defaults = ScriptCommandPolicy.defaults();
    assertFalse(defaults.isFpCmdFakePlayerBlacklisted("Bot_1"));
    assertFalse(defaults.isFpCmdBlacklisted("Bot_1", "say hi"));
  }

  @Test
  void scriptConfigUpgradesV1FileAndReadsV2Blacklist() throws Exception {
    var main = (Main) Main.getInstance();
    String template;
    try (var in = getClass().getResourceAsStream("/script.yml")) {
      assertNotNull(in);
      template = new String(in.readAllBytes(), UTF_8);
    }
    assertTrue(template.contains("version: 2"));
    assertTrue(template.contains("fp-cmd-blacklist:"));

    var marker = template.indexOf("\n# /fp cmd 黑名单");
    assertTrue(marker > 0);
    var v1Text = template.substring(0, marker + 1).replace("version: 2", "version: 1");
    var file = tempDir.resolve("script.yml");
    Files.writeString(file, v1Text, UTF_8);

    var upgraded = new ScriptConfig();
    assertEquals(2, upgraded.getVersion());
    assertTrue(upgraded.getFpCmdBlacklist().isEmpty());
    var upgradedText = Files.readString(file, UTF_8);
    assertEquals(1, upgradedText.split("fp-cmd-blacklist:", -1).length - 1);
    assertTrue(Files.exists(tempDir.resolve("script.yml.bak")));

    var custom =
        """
        version: 2
        fp-cmd-enabled: true
        script-allow-fp-cmd: true
        fp-cmd-blacklist:
          fakeplayers:
            - "NoTouch*"
          rules:
            "Builder_*":
              - "gamemode creative"
              - "tp"
            "OneString": "op"
            "BadNested":
              sub: true
        """;
    Files.writeString(file, custom, UTF_8);

    var config = new ScriptConfig();
    assertEquals(2, config.getVersion());
    assertFalse(config.getFpCmdBlacklist().isEmpty());
    var policy = config.getPolicy();
    assertTrue(policy.isFpCmdFakePlayerBlacklisted("notouch_9"));
    assertTrue(policy.isFpCmdBlacklisted("builder_3", "gamemode creative"));
    assertFalse(policy.isFpCmdBlacklisted("builder_3", "gamemode survival"));
    assertTrue(policy.isFpCmdBlacklisted("onestring", "op Notch"));
    assertFalse(policy.isFpCmdBlacklisted("other", "op"));
    assertFalse(policy.isFpCmdFakePlayerBlacklisted("badnested"));
    assertFalse(policy.isFpCmdBlacklisted("badnested", "sub"));
    assertFalse(policy.isScriptLineAllowed("fp cmd Builder_1 tp 0 64 0"));
    assertTrue(policy.isScriptLineAllowed("fp cmd Other tp 0 64 0"));
    assertTrue(policy.isFpCmdAllowed("gamemode creative"));

    Files.delete(file);
    org.mockito.Mockito.doThrow(new IllegalArgumentException("missing resource"))
        .when(main)
        .saveResource("script.yml", false);
    var fallback = new ScriptConfig();
    assertEquals(2, fallback.getVersion());
    assertTrue(fallback.getFpCmdBlacklist().isEmpty());
    assertDoesNotThrow(() -> fallback.getPolicy().isScriptLineAllowed("fp cmd Bot say hi"));
    assertNotNull(config.getFpCmdBlacklist());
  }
}
