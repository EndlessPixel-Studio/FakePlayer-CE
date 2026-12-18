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
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

@Singleton
public class ScriptCommand extends AbstractCommand {

  private final ScriptManager scriptManager;

  @Inject
  public ScriptCommand(ScriptManager scriptManager) {
    this.scriptManager = scriptManager;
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
}
