package io.github.hello09x.fakeplayer.core.command;

import dev.jorel.commandapi.CommandAPICommand;
import dev.jorel.commandapi.CommandPermission;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

/** 帮助命令的路径、名称匹配与权限判断。 */
final class HelpCommandPaths {

  private HelpCommandPaths() {}

  static @NotNull String base(@NotNull CommandAPICommand root) {
    var aliases = root.getAliases();
    return aliases != null && aliases.length > 0 && !aliases[0].isBlank()
        ? aliases[0]
        : root.getName();
  }

  static @NotNull String child(@NotNull String path, @NotNull String name) {
    return path + " " + name;
  }

  static boolean canUse(@NotNull CommandSender sender, @NotNull CommandAPICommand command) {
    var permission = command.getPermission();
    if (permission == null || permission == CommandPermission.NONE) {
      return true;
    }
    if (permission == CommandPermission.OP) {
      return sender.isOp();
    }
    return permission.getPermission().map(sender::hasPermission).orElse(true);
  }

  static boolean matches(@NotNull CommandAPICommand command, @NotNull String input) {
    if (command.getName().equalsIgnoreCase(input)) {
      return true;
    }
    var aliases = command.getAliases();
    if (aliases != null) {
      for (var alias : aliases) {
        if (alias.equalsIgnoreCase(input)) {
          return true;
        }
      }
    }
    return false;
  }

  static boolean isHelpSubcommand(@NotNull CommandAPICommand command) {
    if ("help".equalsIgnoreCase(command.getName())) {
      return true;
    }
    var aliases = command.getAliases();
    if (aliases != null) {
      for (var alias : aliases) {
        if ("?".equals(alias)) {
          return true;
        }
      }
    }
    return false;
  }

  static int parseIntOr(@NotNull String value, int fallback) {
    try {
      return Integer.parseInt(value);
    } catch (NumberFormatException e) {
      return fallback;
    }
  }
}
