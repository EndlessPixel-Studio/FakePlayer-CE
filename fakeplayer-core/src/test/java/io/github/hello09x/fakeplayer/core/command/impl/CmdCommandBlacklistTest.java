package io.github.hello09x.fakeplayer.core.command.impl;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.jorel.commandapi.executors.CommandArguments;
import dev.jorel.commandapi.wrappers.CommandResult;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.command.Permission;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.script.FpCmdBlacklist;
import io.github.hello09x.fakeplayer.core.script.ScriptCommandPolicy;
import io.github.hello09x.fakeplayer.core.script.ScriptConfig;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import net.kyori.adventure.text.TranslatableComponent;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CmdCommandBlacklistTest {

  private Object previousMain;
  private CommandSender sender;
  private Player fake;

  @BeforeEach
  void setUp() throws Exception {
    var main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("CmdCommandBlacklistTest"));
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    previousMain = field.get(null);
    field.set(null, main);

    sender = callerWithNodes("group.vip");
    fake = mock(Player.class);
    when(fake.getName()).thenReturn("Bot_1");
  }

  @AfterEach
  void tearDown() throws Exception {
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    field.set(null, previousMain);
  }

  private static CommandSender callerWithNodes(String... nodes) {
    var caller = mock(CommandSender.class);
    when(caller.hasPermission(Permission.cmd)).thenReturn(true);
    when(caller.isOp()).thenReturn(true);
    for (var node : nodes) {
      when(caller.hasPermission(node)).thenReturn(true);
    }
    return caller;
  }

  private static boolean hasKey(net.kyori.adventure.text.Component c, String key) {
    return c instanceof TranslatableComponent tc && tc.key().equals(key);
  }

  private void invoke(String commandName, String... commandArgs) throws Exception {
    var scriptConfig = mock(ScriptConfig.class);
    when(scriptConfig.getPolicy()).thenAnswer(inv -> currentPolicy);

    var bukkitCmd = mock(Command.class);
    when(bukkitCmd.getName()).thenReturn(commandName);
    when(bukkitCmd.getLabel()).thenReturn(commandName);
    when(bukkitCmd.testPermission(fake)).thenReturn(true);
    when(bukkitCmd.execute(eq(fake), eq(commandName), any(String[].class))).thenReturn(true);
    var result = new CommandResult(bukkitCmd, commandArgs);

    var args = mock(CommandArguments.class);
    doReturn(fake).when(args).get("name");
    doReturn(result).when(args).get("command");

    var manager = new CmdCommand(scriptConfig);
    try (var lang = mockStatic(LangUtils.class)) {
      manager.cmd(sender, args);

      if (expectedOutcome.equals("blocked_fake")) {
        verify(bukkitCmd, never())
            .execute(any(CommandSender.class), anyString(), any(String[].class));
        verify(bukkitCmd, never()).testPermission(any());
        lang.verify(
            () ->
                LangUtils.send(
                    eq(sender),
                    argThat(c -> hasKey(c, "fakeplayer.command.cmd.error.fakeplayer-blacklisted"))),
            times(1));
      } else if (expectedOutcome.equals("blocked_cmd")) {
        verify(bukkitCmd, never())
            .execute(any(CommandSender.class), anyString(), any(String[].class));
        verify(bukkitCmd, never()).testPermission(any());
        lang.verify(
            () ->
                LangUtils.send(
                    eq(sender),
                    argThat(c -> hasKey(c, "fakeplayer.command.cmd.error.command-blacklisted"))),
            times(1));
      } else if (expectedOutcome.equals("executed")) {
        verify(bukkitCmd, times(1)).execute(eq(fake), eq(commandName), any(String[].class));
        lang.verify(
            () ->
                LangUtils.send(
                    eq(sender), argThat(c -> hasKey(c, "fakeplayer.command.generic.success"))),
            times(1));
      }
    }
  }

  private ScriptCommandPolicy currentPolicy;
  private String expectedOutcome;

  private void runCase(ScriptCommandPolicy policy, String expected, String name, String... cmdArgs)
      throws Exception {
    currentPolicy = policy;
    expectedOutcome = expected;
    invoke(name, cmdArgs);
  }

  private static FpCmdBlacklist.PlayerBan playerBan(
      String pattern, List<String> only, List<String> except) {
    return new FpCmdBlacklist.PlayerBan(pattern, only, except);
  }

  private static FpCmdBlacklist.CommandBan commandBan(
      String pattern, List<String> commands, List<String> only, List<String> except) {
    return new FpCmdBlacklist.CommandBan(pattern, commands, only, except);
  }

  @Test
  void blacklistedFakePlayerIsBlockedEvenForOpAndCaseInsensitive() throws Exception {
    var blacklist =
        new FpCmdBlacklist(
            "group.",
            List.of(),
            List.of(),
            List.of(playerBan("Bot_*", List.of(), List.of())),
            List.of());
    var policy = new ScriptCommandPolicy(true, false, Map.of(), Map.of(), blacklist);

    runCase(policy, "blocked_fake", "gamemode", "creative");
  }

  @Test
  void commandBlacklistAppliesPerPlayerPatternOnly() throws Exception {
    var blacklist =
        new FpCmdBlacklist(
            "group.",
            List.of(),
            List.of(),
            List.of(),
            List.of(commandBan("Bot_*", List.of("gamemode creative"), List.of(), List.of())));
    var policy = new ScriptCommandPolicy(true, false, Map.of(), Map.of(), blacklist);

    runCase(policy, "blocked_cmd", "gamemode", "creative");
    runCase(policy, "executed", "gamemode", "survival");
    runCase(policy, "executed", "say", "hello");

    fake = mock(Player.class);
    when(fake.getName()).thenReturn("Steve");
    runCase(policy, "executed", "gamemode", "creative");
  }

  @Test
  void globalAllowlistRulesStillTakeEffectAlongsideBlacklist() throws Exception {
    var allowRules = Map.of("gamemode", false);
    var blacklist =
        new FpCmdBlacklist(
            "group.",
            List.of(),
            List.of(),
            List.of(playerBan("Other", List.of(), List.of())),
            List.of());
    var policy = new ScriptCommandPolicy(true, false, Map.of(), allowRules, blacklist);

    currentPolicy = policy;
    expectedOutcome = "disabled";

    var scriptConfig = mock(ScriptConfig.class);
    when(scriptConfig.getPolicy()).thenReturn(policy);
    var bukkitCmd = mock(Command.class);
    when(bukkitCmd.getName()).thenReturn("gamemode");
    when(bukkitCmd.getLabel()).thenReturn("gamemode");
    var result = new CommandResult(bukkitCmd, new String[] {"creative"});
    var args = mock(CommandArguments.class);
    doReturn(fake).when(args).get("name");
    doReturn(result).when(args).get("command");

    try (var lang = mockStatic(LangUtils.class)) {
      new CmdCommand(scriptConfig).cmd(sender, args);
      verify(bukkitCmd, never())
          .execute(any(CommandSender.class), anyString(), any(String[].class));
      lang.verify(
          () ->
              LangUtils.send(
                  eq(sender),
                  argThat(c -> hasKey(c, "fakeplayer.command.cmd.error.command-disabled"))),
          times(1));
    }
  }

  @Test
  void groupScopedCommandRuleBlocksOnlyMatchingCallersAtCommandEntry() throws Exception {
    // 只对 default 组调用者禁止 gamemode creative，但 vip 组豁免
    var blacklist =
        new FpCmdBlacklist(
            "group.",
            List.of(),
            List.of(),
            List.of(),
            List.of(
                commandBan(
                    "Bot_*", List.of("gamemode creative"), List.of("default"), List.of("vip"))));
    var policy = new ScriptCommandPolicy(true, false, Map.of(), Map.of(), blacklist);

    sender = callerWithNodes("group.default");
    runCase(policy, "blocked_cmd", "gamemode", "creative");

    // 同一 sender 执行未被该条规则禁止的子命令仍放行
    runCase(policy, "executed", "gamemode", "survival");

    // 不在 only-groups 中的调用者放行
    sender = callerWithNodes("group.guest");
    runCase(policy, "executed", "gamemode", "creative");

    // 同时命中 only-groups 与 except-groups 时豁免优先
    sender = callerWithNodes("group.default", "group.vip");
    runCase(policy, "executed", "gamemode", "creative");
  }

  @Test
  void groupScopedFakePlayerBanAndGlobalExceptApplyAtCommandEntry() throws Exception {
    var blacklist =
        new FpCmdBlacklist(
            "rank.",
            List.of(),
            List.of("admin"),
            List.of(playerBan("Bot_1", List.of("guest"), List.of())),
            List.of());
    var policy = new ScriptCommandPolicy(true, false, Map.of(), Map.of(), blacklist);

    sender = callerWithNodes("rank.guest");
    runCase(policy, "blocked_fake", "say", "hi");

    sender = callerWithNodes();
    runCase(policy, "executed", "say", "hi");

    sender = callerWithNodes("rank.guest", "rank.admin");
    runCase(policy, "executed", "say", "hi");
  }
}
