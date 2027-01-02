package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.*;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;

import com.google.inject.Singleton;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import java.util.StringJoiner;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

@Singleton
public class KillallCommand extends AbstractCommand {

  /** 杀死服务器所有假人 (真实死亡, 而非移除) */
  public void killall(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var names = new StringJoiner(", ");
    for (var fake : manager.getAll()) {
      if (fake.isDead()) {
        continue;
      }
      var name = fake.getName();
      fake.setHealth(0D);
      names.add(name);
    }

    if (names.length() == 0) {
      audit(sender, "killall", null, false, "No matching fake player");
      LangUtils.send(sender, translatable("fakeplayer.command.kill.error.non-killed", GRAY));
      return;
    }
    audit(sender, "killall", names.toString(), true);

    LangUtils.send(
        sender,
        textOfChildren(
            translatable("fakeplayer.command.kill.success.killed", GRAY),
            space(),
            text(names.toString())));
  }
}
