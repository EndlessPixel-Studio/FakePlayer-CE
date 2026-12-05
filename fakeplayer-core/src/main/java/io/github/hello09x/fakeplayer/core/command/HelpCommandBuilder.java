package io.github.hello09x.fakeplayer.core.command;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.textOfChildren;
import static net.kyori.adventure.text.format.NamedTextColor.GOLD;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;

import dev.jorel.commandapi.CommandAPICommand;
import dev.jorel.commandapi.arguments.ArgumentSuggestions;
import dev.jorel.commandapi.arguments.GreedyStringArgument;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

/** 为每个有子命令的节点构造 {@code help} / {@code ?} 子命令。 */
final class HelpCommandBuilder {

  private static final int DEFAULT_PAGE = 1;
  private static final int DEFAULT_SIZE = 10;

  private HelpCommandBuilder() {}

  static @NotNull CommandAPICommand build(
      @NotNull CommandAPICommand command,
      @NotNull String path,
      @NotNull List<CommandAPICommand> subcommands,
      @NotNull CommandHelpLocalizer localizer) {
    var renderer = new HelpPageRenderer(localizer);
    var usages = new ArrayList<CommandHelpGenerator.Usage>(subcommands.size());
    for (var sub : subcommands) {
      var name = text(sub.getName(), GOLD);
      var description = sub.getShortDescription();
      usages.add(
          new CommandHelpGenerator.Usage(
              sub,
              description == null || description.isEmpty()
                  ? name
                  : textOfChildren(name, text(" -", GRAY), renderer.describe(description))));
    }

    var headline = HelpPageRenderer.headline(path);

    return new CommandAPICommand("help")
        .withAliases("?")
        .withShortDescription(localizer.translate("fakeplayer.command.help.description"))
        .withOptionalArguments(
            new GreedyStringArgument("query")
                .replaceSuggestions(
                    ArgumentSuggestions.<CommandSender>strings(
                        info ->
                            usages.stream()
                                .filter(
                                    usage ->
                                        HelpCommandPaths.canUse(info.sender(), usage.command()))
                                .map(usage -> usage.command().getName())
                                .toArray(String[]::new))))
        .executes(
            (sender, args) -> {
              var query = (String) args.getOptional("query").orElse(null);
              if (query == null || query.isBlank()) {
                renderer.showList(sender, usages, headline, path, DEFAULT_PAGE, DEFAULT_SIZE);
                return;
              }

              var parts = query.trim().split("\\s+");
              if (parts[0].chars().allMatch(Character::isDigit)) {
                renderer.showList(
                    sender,
                    usages,
                    headline,
                    path,
                    HelpCommandPaths.parseIntOr(parts[0], DEFAULT_PAGE),
                    parts.length > 1
                        ? HelpCommandPaths.parseIntOr(parts[1], DEFAULT_SIZE)
                        : DEFAULT_SIZE);
                return;
              }

              renderer.showDetail(sender, command, path, parts);
            });
  }
}
