package io.github.hello09x.fakeplayer.core.command;

import dev.jorel.commandapi.CommandAPICommand;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

/** 遍历命令树, 为每个有子命令的节点生成 help 子命令。 */
final class CommandHelpGenerator {

  private CommandHelpGenerator() {}

  static void generate(@NotNull CommandAPICommand root, @NotNull CommandHelpLocalizer localizer) {
    generate(root, HelpCommandPaths.base(root), localizer);
  }

  private static void generate(
      @NotNull CommandAPICommand command,
      @NotNull String path,
      @NotNull CommandHelpLocalizer localizer) {
    var subcommands = command.getSubcommands();
    if (subcommands.isEmpty()) {
      return;
    }

    // config 已有手写 help, 不重复生成
    if (subcommands.stream().anyMatch(HelpCommandPaths::isHelpSubcommand)) {
      for (var sub : subcommands) {
        if (!HelpCommandPaths.isHelpSubcommand(sub)) {
          generate(sub, HelpCommandPaths.child(path, sub.getName()), localizer);
        }
      }
      return;
    }

    command.withSubcommand(HelpCommandBuilder.build(command, path, subcommands, localizer));

    for (var sub : subcommands) {
      generate(sub, HelpCommandPaths.child(path, sub.getName()), localizer);
    }
  }

  record Usage(@NotNull CommandAPICommand command, @NotNull Component component) {}
}
