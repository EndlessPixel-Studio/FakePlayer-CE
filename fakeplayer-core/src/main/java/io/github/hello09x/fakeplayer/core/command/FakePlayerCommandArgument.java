package io.github.hello09x.fakeplayer.core.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import dev.jorel.commandapi.CommandAPIBukkit;
import dev.jorel.commandapi.SuggestionInfo;
import dev.jorel.commandapi.arguments.*;
import dev.jorel.commandapi.executors.CommandArguments;
import dev.jorel.commandapi.wrappers.CommandResult;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import java.util.Arrays;
import java.util.LinkedHashMap;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * @author tanyaofei
 * @since 2024/7/30
 */
public class FakePlayerCommandArgument extends Argument<CommandResult> implements GreedyArgument {

  /**
   * Constructs a {@link CommandArgument} with the given node name.
   *
   * @param nodeName the name of the node for this argument
   */
  public FakePlayerCommandArgument(String nodeName) {
    super(nodeName, () -> StringArgumentType.greedyString());
    applySuggestions();
  }

  private void applySuggestions() {
    super.replaceSuggestions(
        (info, builder) -> {
          // Extract information
          var sender = this.getTarget(info);
          if (sender == null) {
            return Suggestions.empty();
          }
          var commandMap = CommandAPIBukkit.get().getNMS().getSimpleCommandMap();
          var command = info.currentArg().stripLeading();

          // Setup context for errors
          var context = new StringReader(command);

          if (!command.contains(" ")) {
            // Suggesting command name
            ArgumentSuggestions<CommandSender> replacement = replacements.getNextSuggestion(sender);
            if (replacement != null) {
              return replacement.suggest(
                  new SuggestionInfo<>(
                      sender,
                      new CommandArguments(
                          new Object[0],
                          new LinkedHashMap<>(),
                          new String[0],
                          new LinkedHashMap<>(),
                          info.currentInput()),
                      command,
                      command),
                  builder);
            }

            var results = commandMap.tabComplete(sender, command);
            // No applicable commands
            if (results == null) {
              throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
                  .dispatcherUnknownCommand()
                  .createWithContext(context);
            }

            // 玩家端 SimpleCommandMap 可能给命令名加 / 前缀，也可能不加；只去掉确实存在的 /
            boolean playerSender = sender instanceof Player;
            for (String result : results) {
              var suggestion = cleanSuggestion(result, playerSender);
              if (suggestion != null) {
                builder.suggest(suggestion);
              }
            }

            return builder.buildFuture();
          }

          // Verify commandLabel
          var commandLabel = command.substring(0, command.indexOf(" "));
          var target = commandMap.getCommand(commandLabel);
          if (target == null) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
                .dispatcherUnknownCommand()
                .createWithContext(context);
          }

          // Get arguments
          var arguments = splitCommandTokens(command);
          if (arguments.length == 0) {
            return Suggestions.empty();
          }
          if (command.endsWith(" ")) {
            // If command ends with space add an empty argument
            arguments = Arrays.copyOf(arguments, arguments.length + 1);
            arguments[arguments.length - 1] = "";
          }

          // Build suggestion
          builder = builder.createOffset(builder.getStart() + command.lastIndexOf(" ") + 1);

          int lastIndex = arguments.length - 1;
          var previousArguments = Arrays.copyOf(arguments, lastIndex);
          ArgumentSuggestions<CommandSender> replacement =
              replacements.getNextSuggestion(sender, previousArguments);
          if (replacement != null) {
            return replacement.suggest(
                new SuggestionInfo<>(
                    sender,
                    new CommandArguments(
                        previousArguments,
                        new LinkedHashMap<>(),
                        previousArguments,
                        new LinkedHashMap<>(),
                        info.currentInput()),
                    command,
                    arguments[lastIndex]),
                builder);
          }

          // Remove command name from arguments for normal tab-completion
          arguments = Arrays.copyOfRange(arguments, 1, arguments.length);

          // Get location sender is looking at if they are a Player, matching vanilla behavior
          // No builtin Commands use the location parameter, but they could
          Location location = null;
          if (sender instanceof Player) {
            var player = (Player) sender;
            Block block = player.getTargetBlockExact(5, FluidCollisionMode.NEVER);
            if (block != null) {
              location = block.getLocation();
            }
          }

          // Build suggestions for new argument; Bukkit Command#tabComplete 允许返回 null 或含 null 项
          var completions = target.tabComplete(sender, commandLabel, arguments, location);
          if (completions != null) {
            for (var tabCompletion : completions) {
              var suggestion = cleanSuggestion(tabCompletion, false);
              if (suggestion != null) {
                builder.suggest(suggestion);
              }
            }
          }
          return builder.buildFuture();
        });
  }

  SuggestionsBranch<CommandSender> replacements = SuggestionsBranch.suggest();

  /**
   * Replaces the default command suggestions provided by the server with custom suggestions for
   * each argument in the command, starting with the command's name. If a suggestion is null or
   * there isn't any suggestions given for that argument, the suggestions will not be overridden.
   *
   * @param suggestions An array of {@link ArgumentSuggestions} representing the suggestions. Use
   *     the static methods in ArgumentSuggestions to create these.
   * @return the current argument
   */
  @SafeVarargs
  public final FakePlayerCommandArgument replaceSuggestions(
      ArgumentSuggestions<CommandSender>... suggestions) {
    replacements = SuggestionsBranch.suggest(suggestions);
    return this;
  }

  /**
   * Replaces the default command suggestions provided by the server with custom suggestions for
   * each argument in the command, starting with the command's name. If a suggestion is null or
   * there isn't any suggestions given for that argument, the suggestions will not be overridden.
   *
   * @param suggestions An array of {@link ArgumentSuggestions} representing the suggestions. Use
   *     the static methods in ArgumentSuggestions to create these.
   * @return the current argument
   */
  @Override
  public FakePlayerCommandArgument replaceSuggestions(
      ArgumentSuggestions<CommandSender> suggestions) {
    replacements = SuggestionsBranch.suggest(suggestions);
    return this;
  }

  /**
   * Adds {@link SuggestionsBranch} to this CommandArgument. After going through the suggestions
   * provided by {@link CommandArgument#replaceSuggestions(ArgumentSuggestions...)} the suggestions
   * of these branches will be used.
   *
   * @param branches An array of {@link SuggestionsBranch} representing the branching suggestions.
   *     Use {@link SuggestionsBranch#suggest(ArgumentSuggestions...)} to start creating these.
   * @return the current argument
   */
  @SafeVarargs
  public final Argument<CommandResult> branchSuggestions(
      SuggestionsBranch<CommandSender>... branches) {
    replacements.branch(branches);
    return this;
  }

  @Override
  public Class<CommandResult> getPrimitiveType() {
    return CommandResult.class;
  }

  @Override
  public CommandAPIArgumentType getArgumentType() {
    return CommandAPIArgumentType.COMMAND;
  }

  @Override
  public <CommandSourceStack> CommandResult parseArgument(
      CommandContext<CommandSourceStack> cmdCtx, String key, CommandArguments previousArgs)
      throws CommandSyntaxException {
    var command = cmdCtx.getArgument(key, String.class);
    var commandMap = CommandAPIBukkit.get().getNMS().getSimpleCommandMap();
    var context = new StringReader(command);

    var sender =
        CommandAPIBukkit.<CommandSourceStack>get().getSenderForCommand(cmdCtx, false).getSource();
    var target = (Player) previousArgs.get("name");
    if (target == null) {
      throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
          .dispatcherUnknownArgument()
          .createWithContext(context);
    }

    var manager = Main.getInjector().getInstance(FakeplayerManager.class);
    if (sender.isOp()) {
      if (manager.isNotFake(target)) {
        throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
            .dispatcherUnknownCommand()
            .createWithContext(context);
      }
    } else {
      if (manager.get(sender, target.getName()) == null) {
        throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
            .dispatcherUnknownCommand()
            .createWithContext(context);
      }
    }

    var arguments = splitCommandTokens(command);
    if (arguments.length == 0) {
      throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
          .dispatcherUnknownCommand()
          .createWithContext(context);
    }
    var commandLabel = arguments[0];
    var cmd = commandMap.getCommand(commandLabel);
    if (cmd == null) {
      throw CommandSyntaxException.BUILT_IN_EXCEPTIONS
          .dispatcherUnknownCommand()
          .createWithContext(context);
    }

    replacements.enforceReplacements(target, arguments);

    return new CommandResult(cmd, Arrays.copyOfRange(arguments, 1, arguments.length));
  }

  /** 仅对确实带 {@code /} 的补全去前缀；跳过 null 和去后为空串的项，避免截坏首字符或抛越界异常。 */
  static @Nullable String cleanSuggestion(@Nullable String raw, boolean stripSlash) {
    if (raw == null || raw.isEmpty()) {
      return null;
    }
    var value = stripSlash && raw.startsWith("/") ? raw.substring(1) : raw;
    return value.isEmpty() ? null : value;
  }

  /** 按任意空白切分命令 token 并去掉首尾空白，避免连续空格产生空参数或全空白导致下标越界。 */
  static String[] splitCommandTokens(String command) {
    var trimmed = command.strip();
    return trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");
  }

  private @Nullable Player getTarget(@NotNull SuggestionInfo<CommandSender> info) {
    // previousArgs 已由 CommandAPI 解析并做过假人权限校验，直接用解析出的 Player 实例
    return info.previousArgs().get("name") instanceof Player player ? player : null;
  }
}
