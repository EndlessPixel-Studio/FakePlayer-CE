package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;
import static net.kyori.adventure.text.format.NamedTextColor.RED;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException;
import dev.jorel.commandapi.executors.CommandArguments;
import dev.jorel.commandapi.wrappers.CommandResult;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.command.Permission;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.script.ScriptConfig;
import java.util.Objects;
import java.util.logging.Logger;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

@Singleton
public class CmdCommand extends AbstractCommand {

  private final Logger log = Main.getInstance().getLogger();
  private final ScriptConfig scriptConfig;

  @Inject
  public CmdCommand(ScriptConfig scriptConfig) {
    this.scriptConfig = scriptConfig;
  }

  /** 假人执行命令 */
  public void cmd(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = super.getFakeplayer(sender, args);
    var command = Objects.requireNonNull((CommandResult) args.get("command"));

    var name = command.command().getName();
    var commandLine = stringifyCommand(command);
    if (!sender.hasPermission(Permission.cmd)) {
      audit(sender, "cmd", fake.getName(), false, "No permission", commandLine);
      LangUtils.send(sender, translatable("fakeplayer.command.cmd.error.no-permission", RED));
      return;
    }

    var policy = scriptConfig.getPolicy();
    if (!policy.isFpCmdEnabled()) {
      audit(sender, "cmd", fake.getName(), false, "Command execution is disabled", commandLine);
      LangUtils.send(sender, translatable("fakeplayer.command.cmd.error.disabled", RED));
      return;
    }

    if (!sender.isOp() && (name.equals("fakeplayer") || name.equals("fp"))) {
      LangUtils.send(sender, translatable("fakeplayer.command.cmd.error.no-permission", RED));
      return;
    }

    if (!policy.isFpCmdAllowed(commandLine)) {
      audit(sender, "cmd", fake.getName(), false, "Command is disabled by policy", commandLine);
      LangUtils.send(
          sender, translatable("fakeplayer.command.cmd.error.command-disabled", RED, text(name)));
      return;
    }

    if (policy.isFpCmdFakePlayerBlacklisted(sender, fake.getName())) {
      LangUtils.send(
          sender,
          translatable(
              "fakeplayer.command.cmd.error.fakeplayer-blacklisted", RED, text(fake.getName())));
      return;
    }

    if (policy.isFpCmdBlacklisted(sender, fake.getName(), commandLine)) {
      LangUtils.send(
          sender,
          translatable(
              "fakeplayer.command.cmd.error.command-blacklisted",
              RED,
              text(name),
              text(fake.getName())));
      return;
    }

    if (!command.command().testPermission(fake)) {
      audit(sender, "cmd", fake.getName(), false, "Fake player has no permission", commandLine);
      LangUtils.send(
          sender,
          translatable(
                  "fakeplayer.command.cmd.error.fakeplayer-has-no-permission", text(fake.getName()))
              .color(RED));
      return;
    }

    if (!command.execute(fake)) {
      audit(sender, "cmd", fake.getName(), false, "Command execution failed", commandLine);
      LangUtils.send(sender, translatable("fakeplayer.command.cmd.error.execute-failed", RED));
      return;
    }

    audit(sender, "cmd", fake.getName(), true, null, commandLine);
    LangUtils.send(sender, translatable("fakeplayer.command.generic.success", GRAY));

    log.info("%s issued server command: %s".formatted(fake.getName(), commandLine));
  }

  private static @NotNull String stringifyCommand(@NotNull CommandResult command) {
    var builder = new StringBuilder("/");
    builder.append(command.command().getName());
    if (command.args() != null && command.args().length > 0) {
      builder.append(" ").append(String.join(" ", command.args()));
    }
    return builder.toString();
  }
}
