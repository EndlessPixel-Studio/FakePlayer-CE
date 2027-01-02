package io.github.hello09x.fakeplayer.core.script;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.command.CommandSender;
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

  private static CommandSender senderWithNodes(String... nodes) {
    var sender = mock(CommandSender.class);
    for (var node : nodes) {
      when(sender.hasPermission(node)).thenReturn(true);
    }
    return sender;
  }

  private static FpCmdBlacklist.PlayerBan playerBan(String pattern) {
    return new FpCmdBlacklist.PlayerBan(pattern, List.of(), List.of());
  }

  private static FpCmdBlacklist.CommandBan commandBan(String pattern, String... commands) {
    return new FpCmdBlacklist.CommandBan(pattern, List.of(commands), List.of(), List.of());
  }

  private static FpCmdBlacklist simple(
      List<FpCmdBlacklist.PlayerBan> players, List<FpCmdBlacklist.CommandBan> rules) {
    return new FpCmdBlacklist("group.", List.of(), List.of(), players, rules);
  }

  @Test
  void exactAndWildcardFakePlayerMatchingIsCaseInsensitiveAndLiteralSafe() {
    var blacklist =
        simple(
            List.of(
                playerBan("ProtectedDummy"),
                playerBan("Bot_*"),
                playerBan("Guard?"),
                playerBan("Bot(1)")),
            List.of());

    assertFalse(blacklist.isEmpty());
    assertTrue(blacklist.isFakePlayerBanned(null, "protecteddummy"));
    assertTrue(blacklist.isFakePlayerBanned(null, "PROTECTEDDUMMY"));
    assertTrue(blacklist.isFakePlayerBanned(null, "Bot_01"));
    assertTrue(blacklist.isFakePlayerBanned(null, "bot_"));
    assertTrue(blacklist.isFakePlayerBanned(null, "BOT_ALPHA_2"));
    assertTrue(blacklist.isFakePlayerBanned(null, "guard7"));
    assertFalse(blacklist.isFakePlayerBanned(null, "guard77"));
    assertFalse(blacklist.isFakePlayerBanned(null, "guard"));
    assertTrue(blacklist.isFakePlayerBanned(null, "Bot(1)"));
    assertFalse(blacklist.isFakePlayerBanned(null, "Bot1"));
    assertFalse(blacklist.isFakePlayerBanned(null, "Other"));
    assertFalse(blacklist.isFakePlayerBanned(null, ""));
    assertFalse(blacklist.isFakePlayerBanned(null, null));
    assertFalse(blacklist.isCommandBanned(null, "Bot_01", "gamemode creative"));
  }

  @Test
  void perPlayerCommandPrefixesComposeWithGlobalStarRule() {
    var blacklist =
        simple(
            List.of(),
            List.of(
                commandBan("Bot_*", "gamemode creative", "/tp", "minecraft:op"),
                commandBan("*", "stop", "whitelist add")));

    assertTrue(blacklist.isCommandBanned(null, "Bot_1", "gamemode creative"));
    assertTrue(blacklist.isCommandBanned(null, "BOT_2", "/GAMEMODE   creative  now"));
    assertFalse(blacklist.isCommandBanned(null, "Bot_1", "gamemode survival"));
    assertTrue(blacklist.isCommandBanned(null, "Bot_1", "tp 0 64 0"));
    assertTrue(blacklist.isCommandBanned(null, "Bot_1", "minecraft:op Steve"));
    assertFalse(blacklist.isCommandBanned(null, "Steve", "gamemode creative"));
    assertTrue(blacklist.isCommandBanned(null, "Steve", "stop"));
    assertTrue(blacklist.isCommandBanned(null, "Bot_1", "stop"));
    assertTrue(blacklist.isCommandBanned(null, "Steve", "whitelist add Alex"));
    assertFalse(blacklist.isCommandBanned(null, "Steve", "whitelist off"));
    assertFalse(blacklist.isCommandBanned(null, "Steve", "   "));
    assertFalse(blacklist.isCommandBanned(null, null, "stop"));
    assertFalse(blacklist.isCommandBanned(null, "Bot_1", null));

    assertTrue(FpCmdBlacklist.EMPTY.isEmpty());
    assertFalse(FpCmdBlacklist.EMPTY.isFakePlayerBanned(null, "Bot_1"));
    assertFalse(FpCmdBlacklist.EMPTY.isCommandBanned(null, "Bot_1", "stop"));
  }

  @Test
  void unscopedRulesNeverQueryPermissionsEvenWithSender() {
    var blacklist = simple(List.of(playerBan("Bot_*")), List.of(commandBan("Bot_*", "tp")));
    var sender = senderWithNodes("group.vip");

    assertTrue(blacklist.isFakePlayerBanned(sender, "Bot_1"));
    assertTrue(blacklist.isCommandBanned(sender, "Bot_1", "tp 0 64 0"));
    verify(sender, never()).hasPermission(anyString());
  }

  @Test
  void scriptPolicyAndParserRejectBlacklistedFpCmdBeforeExecution() {
    var blacklist =
        simple(
            List.of(playerBan("ProtectedDummy")),
            List.of(commandBan("Bot_*", "gamemode creative")));
    var policy = new ScriptCommandPolicy(true, true, Map.of(), Map.of(), blacklist);

    assertFalse(policy.isScriptLineAllowed("fp cmd ProtectedDummy say hi"));
    assertFalse(policy.isScriptLineAllowed("fakeplayer cmd protecteddummy say hi"));
    assertFalse(policy.isScriptLineAllowed("fp cmd Bot_1 gamemode creative"));
    assertTrue(policy.isScriptLineAllowed("fp cmd Bot_1 gamemode survival"));
    assertTrue(policy.isScriptLineAllowed("fp cmd Steve gamemode creative"));
    assertTrue(policy.isScriptLineAllowed("fp cmd"));
    assertTrue(policy.isScriptLineAllowed("fp cmd Bot_1"));
    assertFalse(policy.isScriptLineAllowed("fp cmd ProtectedDummy"));

    var sender = senderWithNodes();
    assertTrue(policy.isScriptLineAllowed(sender, "fp cmd"));
    assertTrue(policy.isScriptLineAllowed(sender, "fp cmd Bot_1"));
    assertFalse(policy.isScriptLineAllowed(sender, "fp cmd ProtectedDummy"));
    assertFalse(policy.isScriptLineAllowed(sender, "fp cmd Bot_1 gamemode creative"));

    var ex =
        assertThrows(
            ScriptParser.ScriptParseException.class,
            () ->
                ScriptParser.parse(
                    List.of("fp cmd Bot_1 gamemode creative", "fp spawn Bot_2"), policy));
    assertEquals(ScriptParser.ErrorType.COMMAND_DISABLED, ex.type());
    assertEquals(1, ex.lineNumber());

    var defaults = ScriptCommandPolicy.defaults();
    assertFalse(defaults.isFpCmdFakePlayerBlacklisted(null, "Bot_1"));
    assertFalse(defaults.isFpCmdBlacklisted(null, "Bot_1", "say hi"));
  }

  @Test
  void onlyGroupsRestrictRulesToMatchingCallerGroups() throws Exception {
    var blacklist =
        new FpCmdBlacklist(
            "group.",
            List.of(),
            List.of(),
            List.of(new FpCmdBlacklist.PlayerBan("Bot_*", List.of("vip"), List.of())),
            List.of(
                new FpCmdBlacklist.CommandBan(
                    "Bot_*", List.of("gamemode creative"), List.of("vip"), List.of())));
    var policy = new ScriptCommandPolicy(true, true, Map.of(), Map.of(), blacklist);

    var vip = senderWithNodes("group.vip");
    var guest = senderWithNodes("group.default");

    assertTrue(blacklist.isFakePlayerBanned(vip, "bot_1"));
    assertFalse(blacklist.isFakePlayerBanned(guest, "bot_1"));
    assertFalse(blacklist.isFakePlayerBanned(null, "bot_1"));

    assertTrue(blacklist.isCommandBanned(vip, "bot_1", "gamemode creative"));
    assertFalse(blacklist.isCommandBanned(guest, "bot_1", "gamemode creative"));
    assertFalse(blacklist.isCommandBanned(vip, "bot_1", "gamemode survival"));

    // 解析期没有 sender：带组条件的规则跳过预检，交给运行时与 /fp cmd 按真实 sender 判断
    assertTrue(policy.isScriptLineAllowed("fp cmd Bot_1 gamemode creative"));
    assertEquals(1, ScriptParser.parse(List.of("fp cmd Bot_1 gamemode creative"), policy).size());
    assertFalse(policy.isScriptLineAllowed(vip, "fp cmd Bot_1 gamemode creative"));
    assertTrue(policy.isScriptLineAllowed(guest, "fp cmd Bot_1 gamemode creative"));
    assertFalse(policy.isScriptLineAllowed(vip, "fp cmd Bot_1"));
    assertTrue(policy.isScriptLineAllowed(vip, "fp cmd"));
  }

  @Test
  void exceptGroupsTakePrecedenceOverOnlyGroups() {
    var blacklist =
        new FpCmdBlacklist(
            "group.",
            List.of(),
            List.of(),
            List.of(new FpCmdBlacklist.PlayerBan("Bot_*", List.of("vip", "mod"), List.of("admin"))),
            List.of(
                new FpCmdBlacklist.CommandBan("*", List.of("stop"), List.of(), List.of("admin"))));

    var vipAndAdmin = senderWithNodes("group.vip", "group.admin");
    var vipOnly = senderWithNodes("group.vip");
    var adminOnly = senderWithNodes("group.admin");

    assertFalse(blacklist.isFakePlayerBanned(vipAndAdmin, "Bot_1"));
    assertTrue(blacklist.isFakePlayerBanned(vipOnly, "Bot_1"));
    assertFalse(blacklist.isFakePlayerBanned(adminOnly, "Bot_1"));

    assertFalse(blacklist.isCommandBanned(vipAndAdmin, "Bot_1", "stop"));
    assertFalse(blacklist.isCommandBanned(adminOnly, "Bot_1", "stop"));
    assertTrue(blacklist.isCommandBanned(vipOnly, "Bot_1", "stop"));
  }

  @Test
  void globalAndRuleScopesIntersectInsteadOfUnion() {
    var blacklist =
        new FpCmdBlacklist(
            "group.",
            List.of("vip"),
            List.of("admin"),
            List.of(
                new FpCmdBlacklist.PlayerBan("Plain", List.of(), List.of()),
                new FpCmdBlacklist.PlayerBan("Narrow", List.of("mod"), List.of())),
            List.of(
                new FpCmdBlacklist.CommandBan("Narrow", List.of("tp"), List.of("mod"), List.of())));

    var vipMod = senderWithNodes("group.vip", "group.mod");
    var modOnly = senderWithNodes("group.mod");
    var vipOnly = senderWithNodes("group.vip");
    var allThree = senderWithNodes("group.vip", "group.mod", "group.admin");

    assertTrue(blacklist.isFakePlayerBanned(vipOnly, "Plain"));
    assertFalse(blacklist.isFakePlayerBanned(modOnly, "Plain"));

    assertTrue(blacklist.isFakePlayerBanned(vipMod, "Narrow"));
    assertFalse(blacklist.isFakePlayerBanned(modOnly, "Narrow"));
    assertFalse(blacklist.isFakePlayerBanned(vipOnly, "Narrow"));

    assertTrue(blacklist.isCommandBanned(vipMod, "Narrow", "tp 0 0 0"));
    assertFalse(blacklist.isCommandBanned(modOnly, "Narrow", "tp 0 0 0"));
    assertFalse(blacklist.isCommandBanned(vipOnly, "Narrow", "tp 0 0 0"));

    // 全局豁免组命中后所有规则都豁免
    assertFalse(blacklist.isFakePlayerBanned(allThree, "Plain"));
    assertFalse(blacklist.isFakePlayerBanned(allThree, "Narrow"));
    assertFalse(blacklist.isCommandBanned(allThree, "Narrow", "tp 0 0 0"));
  }

  @Test
  void customPrefixExplicitPermNodesAndBlankEntries() {
    var customPrefix =
        new FpCmdBlacklist(
            "rank.",
            List.of(),
            List.of(),
            List.of(new FpCmdBlacklist.PlayerBan("Bot", List.of("vip"), List.of())),
            List.of());
    assertTrue(customPrefix.isFakePlayerBanned(senderWithNodes("rank.vip"), "Bot"));
    assertFalse(customPrefix.isFakePlayerBanned(senderWithNodes("group.vip"), "Bot"));

    var explicitPerm =
        new FpCmdBlacklist(
            null,
            List.of(),
            List.of("PERM:Custom.Root"),
            List.of(new FpCmdBlacklist.PlayerBan("Bot", List.of("PERM:Rank.Vip"), List.of())),
            List.of());
    var permHolder = senderWithNodes("rank.vip", "group.custom.root");
    var rootHolder = senderWithNodes("rank.vip", "custom.root");
    assertTrue(explicitPerm.isFakePlayerBanned(permHolder, "Bot"));
    assertFalse(explicitPerm.isFakePlayerBanned(rootHolder, "Bot"));

    var blankPrefixFallback =
        new FpCmdBlacklist(
            "   ", List.of(" ", "perm:", ""), List.of(), List.of(playerBan("Bot")), List.of());
    assertTrue(blankPrefixFallback.isFakePlayerBanned(senderWithNodes(), "Bot"));
  }

  @Test
  void scriptConfigUpgradesV1AndV2FilesAndReadsV3GroupScopes() throws Exception {
    var main = (Main) Main.getInstance();
    String template;
    try (var in = getClass().getResourceAsStream("/script.yml")) {
      assertNotNull(in);
      template = new String(in.readAllBytes(), UTF_8);
    }
    assertTrue(template.contains("version: 4"));
    assertTrue(template.contains("fp-cmd-blacklist:"));
    assertTrue(template.contains("group-permission-prefix:"));

    var marker = template.indexOf("\n# /fp cmd 黑名单");
    assertTrue(marker > 0);
    var v1Text = template.substring(0, marker + 1).replace("version: 4", "version: 1");
    var file = tempDir.resolve("script.yml");
    Files.writeString(file, v1Text, UTF_8);

    var upgraded = new ScriptConfig();
    assertEquals(4, upgraded.getVersion());
    assertTrue(upgraded.getFpCmdBlacklist().isEmpty());
    var upgradedText = Files.readString(file, UTF_8);
    assertEquals(1, upgradedText.split("fp-cmd-blacklist:", -1).length - 1);
    var backupDir = tempDir.resolve("config-backup");
    assertTrue(Files.isDirectory(backupDir));
    try (var backups = Files.list(backupDir)) {
      assertTrue(
          backups.anyMatch(
              path ->
                  path.getFileName()
                      .toString()
                      .matches("script\\.yml\\.\\d{8}-\\d{6}(-\\d+)?\\.bak")));
    }

    // v2 已有 fp-cmd-blacklist 节：升级只向节内补新键，不重复生成顶层节，且保留原黑名单
    var v2Text =
        """
        version: 2
        fp-cmd-enabled: true
        script-allow-fp-cmd: true
        fp-cmd-blacklist:
          fakeplayers:
            - "OldBot"
          rules:
            "Farm_*":
              - "tp"
        """;
    Files.writeString(file, v2Text, UTF_8);
    var upgradedFromV2 = new ScriptConfig();
    assertEquals(4, upgradedFromV2.getVersion());
    var v2UpgradedText = Files.readString(file, UTF_8);
    assertEquals(1, v2UpgradedText.split("(?m)^fp-cmd-blacklist:", -1).length - 1);
    assertEquals(1, v2UpgradedText.split("group-permission-prefix:", -1).length - 1);
    assertTrue(upgradedFromV2.getPolicy().isFpCmdFakePlayerBlacklisted(null, "oldbot"));
    assertTrue(upgradedFromV2.getPolicy().isFpCmdBlacklisted(null, "farm_2", "tp 0 0 0"));

    var custom =
        """
        version: 3
        fp-cmd-enabled: true
        script-allow-fp-cmd: true
        fp-cmd-blacklist:
          group-permission-prefix: "rank."
          only-groups: "staff"
          except-groups: ["perm:custom.root"]
          fakeplayers:
            - "PlainBot"
            - pattern: "VipOnly_*"
              only-groups: "vip"
              except-groups: ["admin"]
            - pattern: ""
            - 123
          rules:
            "Builder_*":
              commands: ["gamemode creative", "tp"]
              only-groups: ["vip"]
              except-groups: ["admin"]
            "Miner_*":
              commands: "mine"
            "*":
              commands: ["stop"]
              except-groups: "vip"
            "MissingCommands":
              only-groups: ["vip"]
            "BadScalar": 42
            "OneString": "op"
        """;
    Files.writeString(file, custom, UTF_8);

    var config = new ScriptConfig();
    assertEquals(4, config.getVersion());
    assertFalse(config.getFpCmdBlacklist().isEmpty());
    var policy = config.getPolicy();

    var staff = senderWithNodes("rank.staff");
    var guest = senderWithNodes("group.staff", "group.vip");
    var staffVip = senderWithNodes("rank.staff", "rank.vip");
    var staffVipAdmin = senderWithNodes("rank.staff", "rank.vip", "rank.admin");
    var staffRoot = senderWithNodes("rank.staff", "custom.root");

    // 全局 only-groups 为单字符串 staff：非 staff 调用者不受任何规则限制
    assertFalse(policy.isFpCmdFakePlayerBlacklisted(guest, "PlainBot"));
    assertTrue(policy.isFpCmdFakePlayerBlacklisted(staff, "plainbot"));
    assertFalse(policy.isFpCmdFakePlayerBlacklisted(staffRoot, "PlainBot"));

    assertTrue(policy.isFpCmdFakePlayerBlacklisted(staffVip, "VipOnly_1"));
    assertFalse(policy.isFpCmdFakePlayerBlacklisted(staff, "VipOnly_1"));
    assertFalse(policy.isFpCmdFakePlayerBlacklisted(staffVipAdmin, "VipOnly_1"));

    assertTrue(policy.isFpCmdBlacklisted(staffVip, "builder_1", "gamemode creative"));
    assertFalse(policy.isFpCmdBlacklisted(staffVip, "builder_1", "gamemode survival"));
    assertFalse(policy.isFpCmdBlacklisted(staffVipAdmin, "builder_1", "gamemode creative"));
    assertFalse(policy.isFpCmdBlacklisted(staff, "builder_1", "tp 0 64 0"));

    // 单条规则无组条件时仍受全局 only-groups 约束
    assertTrue(policy.isFpCmdBlacklisted(staff, "miner_1", "mine"));
    assertFalse(policy.isFpCmdBlacklisted(guest, "miner_1", "mine"));

    assertTrue(policy.isFpCmdBlacklisted(staff, "other", "stop"));
    assertFalse(policy.isFpCmdBlacklisted(staffVip, "other", "stop"));
    assertTrue(policy.isFpCmdBlacklisted(staff, "onestring", "op Notch"));
    assertFalse(policy.isFpCmdBlacklisted(staff, "badscalar", "42"));
    assertFalse(policy.isFpCmdBlacklisted(staff, "missingcommands", "x"));

    // 组条件规则不在解析期整体拒绝脚本，但运行时按 sender 拦截
    assertTrue(policy.isScriptLineAllowed("fp cmd VipOnly_1 say hi"));
    assertFalse(policy.isScriptLineAllowed(staffVip, "fp cmd VipOnly_1 say hi"));
    assertTrue(policy.isScriptLineAllowed(staff, "fp cmd VipOnly_1 say hi"));
    assertFalse(policy.isScriptLineAllowed(staff, "fp cmd PlainBot say hi"));
    assertTrue(policy.isScriptLineAllowed(staffRoot, "fp cmd PlainBot say hi"));
    assertTrue(policy.isFpCmdAllowed("gamemode creative"));

    Files.delete(file);
    org.mockito.Mockito.doThrow(new IllegalArgumentException("missing resource"))
        .when(main)
        .saveResource("script.yml", false);
    var fallback = new ScriptConfig();
    assertEquals(4, fallback.getVersion());
    assertTrue(fallback.getFpCmdBlacklist().isEmpty());
    assertDoesNotThrow(() -> fallback.getPolicy().isScriptLineAllowed("fp cmd Bot say hi"));
    assertNotNull(config.getFpCmdBlacklist());
  }
}
