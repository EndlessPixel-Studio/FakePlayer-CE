package io.github.hello09x.fakeplayer.core.command;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.jorel.commandapi.CommandAPICommand;
import dev.jorel.commandapi.SuggestionInfo;
import dev.jorel.commandapi.arguments.GreedyStringArgument;
import dev.jorel.commandapi.arguments.StringArgument;
import dev.jorel.commandapi.arguments.TextArgument;
import dev.jorel.commandapi.commandsenders.AbstractCommandSender;
import dev.jorel.commandapi.executors.CommandArguments;
import dev.jorel.commandapi.executors.ExecutionInfo;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.logging.Logger;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CommandExpansionAndArgumentTest {

  private Object previousMain;

  @BeforeEach
  void setUp() throws Exception {
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("CommandExpansionAndArgumentTest"));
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

  private static boolean isWrapped(CommandAPICommand command) {
    var normal = command.getExecutor().getNormalExecutors();
    return !normal.isEmpty() && normal.get(0).getClass().getSimpleName().equals("NormalWrapper");
  }

  @Test
  void onlyFakePlayerTargetNameArgumentsAreWrappedForDashA() {
    var root =
        new CommandAPICommand("fp")
            .withSubcommands(
                new CommandAPICommand("packet")
                    .withSubcommands(
                        new CommandAPICommand("kick")
                            .withArguments(new TextArgument("name"))
                            .executes((s, a) -> {}),
                        new CommandAPICommand("say")
                            .withArguments(
                                new TextArgument("name"), new GreedyStringArgument("message"))
                            .executes((s, a) -> {})),
                new CommandAPICommand("script")
                    .withSubcommands(
                        new CommandAPICommand("run")
                            .withArguments(CommandSupports.scriptName("name"))
                            .executes((s, a) -> {})),
                new CommandAPICommand("rename")
                    .withArguments(
                        CommandSupports.fakeplayerName("name"), new StringArgument("new-name"))
                    .executes((s, a) -> {}),
                new CommandAPICommand("jump")
                    .withSubcommands(
                        new CommandAPICommand("once")
                            .withArguments(CommandSupports.fakeplayer("name"))
                            .executes((s, a) -> {})),
                new CommandAPICommand("say")
                    .withSubcommands(
                        new CommandAPICommand("once")
                            .withArguments(
                                CommandSupports.fakeplayerName("name"),
                                new GreedyStringArgument("message"))
                            .executes((s, a) -> {})));

    new AllTargetExpansion(mock(FakeplayerManager.class)).apply(root);

    var packet = (CommandAPICommand) root.getSubcommands().get(0);
    var scriptRun = (CommandAPICommand) root.getSubcommands().get(1).getSubcommands().get(0);
    var rename = (CommandAPICommand) root.getSubcommands().get(2);
    var jumpOnce = root.getSubcommands().get(3).getSubcommands().get(0);
    var sayOnce = root.getSubcommands().get(4).getSubcommands().get(0);

    assertFalse(isWrapped((CommandAPICommand) packet.getSubcommands().get(0)));
    assertFalse(isWrapped((CommandAPICommand) packet.getSubcommands().get(1)));
    assertFalse(isWrapped(scriptRun));
    assertFalse(isWrapped(rename));
    assertTrue(isWrapped(jumpOnce));
    assertTrue(isWrapped(sayOnce));
  }

  @SuppressWarnings({"rawtypes", "unchecked"})
  private static ExecutionInfo mockInfo(CommandSender sender, String rawName, Object parsedName) {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("name", parsedName);
    Map<String, String> raw = new LinkedHashMap<>();
    raw.put("name", rawName);
    var cargs = new CommandArguments(new Object[0], values, new String[] {rawName}, raw, "fp cmd");
    ExecutionInfo info = mock(ExecutionInfo.class);
    when(info.args()).thenReturn(cargs);
    when(info.sender()).thenReturn(sender);
    when(info.senderWrapper()).thenReturn(mock(AbstractCommandSender.class));
    return info;
  }

  @Test
  void expansionUsesTargetPredicateAndAvoidsNullPlayerLookup() throws Exception {
    var manager = mock(FakeplayerManager.class);
    Predicate<Player> awake = p -> !p.isSleeping();
    var bot = mock(Player.class);
    when(bot.getName()).thenReturn("AwakeBot");
    when(manager.getAll(awake)).thenReturn(List.of(bot));

    var received = new ArrayList<String>();
    var sleep =
        new CommandAPICommand("sleep")
            .withArguments(CommandSupports.fakeplayer("name", awake))
            .executes(
                (sender, args) -> {
                  var target = (Player) args.get("name");
                  if (target != null) {
                    received.add(target.getName());
                  }
                });
    new AllTargetExpansion(manager).apply(sleep);

    var sender = mock(CommandSender.class);
    when(sender.isOp()).thenReturn(true);
    var info = mockInfo(sender, "-a", null);

    for (var exec : sleep.getExecutor().getNormalExecutors()) {
      exec.run(info);
    }

    assertEquals(List.of("AwakeBot"), received);
    verify(manager).getAll(awake);
    verify(manager, never()).getAll();
  }

  @Test
  void stringNameArgumentExpansionInjectsStringName() throws Exception {
    var manager = mock(FakeplayerManager.class);
    var bot = mock(Player.class);
    when(bot.getName()).thenReturn("BotOne");
    when(manager.getAll(org.mockito.ArgumentMatchers.<Predicate<Player>>isNull()))
        .thenReturn(List.of(bot));

    var received = new ArrayList<Object>();
    var once =
        new CommandAPICommand("once")
            .withArguments(CommandSupports.fakeplayerName("name"))
            .executes(
                (sender, args) -> {
                  received.add(args.get("name"));
                });
    new AllTargetExpansion(manager).apply(once);

    var sender = mock(CommandSender.class);
    when(sender.isOp()).thenReturn(true);
    for (var exec : once.getExecutor().getNormalExecutors()) {
      exec.run(mockInfo(sender, "-a", "-a"));
    }

    assertEquals(List.of("BotOne"), received);
  }

  @Test
  void cleanSuggestionOnlyStripsExistingSlashAndDropsEmpty() {
    assertEquals("tp", FakePlayerCommandArgument.cleanSuggestion("/tp", true));
    assertEquals("tp", FakePlayerCommandArgument.cleanSuggestion("tp", true));
    assertNull(FakePlayerCommandArgument.cleanSuggestion("", true));
    assertNull(FakePlayerCommandArgument.cleanSuggestion("/", true));
    assertNull(FakePlayerCommandArgument.cleanSuggestion(null, true));
    assertEquals("/tp", FakePlayerCommandArgument.cleanSuggestion("/tp", false));
    assertNull(FakePlayerCommandArgument.cleanSuggestion(null, false));
  }

  @Test
  void splitCommandTokensCollapsesExtraSpacesAndHandlesBlank() {
    assertArrayEquals(
        new String[] {"tp", "0", "64", "0"},
        FakePlayerCommandArgument.splitCommandTokens("tp  0 64 0"));
    assertArrayEquals(
        new String[] {"tp", "0"}, FakePlayerCommandArgument.splitCommandTokens("  tp   0  "));
    assertArrayEquals(new String[0], FakePlayerCommandArgument.splitCommandTokens("   "));
    assertArrayEquals(new String[0], FakePlayerCommandArgument.splitCommandTokens(""));
  }

  @Test
  @SuppressWarnings({"rawtypes", "unchecked"})
  void suggestionTargetUsesParsedPlayerFromPreviousArgsRegardlessOfSpacing() throws Exception {
    var player = mock(Player.class);
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("name", player);
    var previousArgs =
        new CommandArguments(
            new Object[] {player},
            values,
            new String[] {"Bot1"},
            Map.of("name", "Bot1"),
            "fp  run   Bot1   tp");

    var info =
        new SuggestionInfo<CommandSender>(mock(CommandSender.class), previousArgs, "tp", "tp");
    Method method =
        FakePlayerCommandArgument.class.getDeclaredMethod("getTarget", SuggestionInfo.class);
    method.setAccessible(true);
    var target = method.invoke(new FakePlayerCommandArgument("command"), info);
    assertEquals(player, target);
  }
}
