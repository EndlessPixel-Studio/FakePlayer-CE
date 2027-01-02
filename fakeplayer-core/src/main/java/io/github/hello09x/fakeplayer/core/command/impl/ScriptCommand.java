package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.GOLD;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.script.ScriptManager;
import io.github.hello09x.fakeplayer.core.script.ScriptTriggerManager;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

@Singleton
public class ScriptCommand extends AbstractCommand {

  private final ScriptManager scriptManager;
  private final ScriptTriggerManager triggerManager;

  @Inject
  public ScriptCommand(ScriptManager scriptManager, ScriptTriggerManager triggerManager) {
    this.scriptManager = scriptManager;
    this.triggerManager = triggerManager;
  }

  public void run(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var name = args.get("name");
    if (name == null) {
      return;
    }
    scriptManager.run(sender, name.toString());
  }

  public void list(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var scripts = scriptManager.listScripts();
    if (scripts.isEmpty()) {
      LangUtils.send(sender, translatable("fakeplayer.command.script.list.empty", GRAY));
      return;
    }
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.script.list.header", GRAY, text(String.valueOf(scripts.size()))));
    LangUtils.send(sender, text(String.join(", ", scripts), GOLD));
  }

  public void triggers(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var triggers = triggerManager.describe();
    if (triggers.isEmpty()) {
      LangUtils.send(sender, translatable("fakeplayer.command.script.triggers.empty", GRAY));
      return;
    }
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.script.triggers.header",
            GRAY,
            text(String.valueOf(triggers.size()))));
    for (var line : triggers) {
      LangUtils.send(sender, text(line, GOLD));
    }
  }
}
