package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.translatable;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

/** {@code /fp follow} 与 {@code /fp followstop}：让假人持续跟随目标玩家。 */
@Singleton
public class FollowCommand extends AbstractCommand {

  private final ActionManager actionManager;

  @Inject
  public FollowCommand(ActionManager actionManager) {
    this.actionManager = actionManager;
  }

  public void start(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var targetName = (String) args.get("target");
    var target = targetName == null ? null : Bukkit.getPlayerExact(targetName);
    if (target == null) {
      LangUtils.send(sender, translatable("fakeplayer.command.follow.error.player-not-found"));
      return;
    }

    var fake = getFakeplayer(sender, args);
    var setting = ActionSetting.continuous();
    setting.message = target.getUniqueId().toString();
    Schedulers.entity(
        Main.getInstance(), fake, () -> actionManager.setAction(fake, "follow", setting));
    LangUtils.send(sender, translatable("fakeplayer.command.follow.started"));
  }

  public void stop(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = getFakeplayer(sender, args);
    Schedulers.entity(
        Main.getInstance(),
        fake,
        () -> actionManager.setAction(fake, "follow", ActionSetting.stop()));
    LangUtils.send(sender, translatable("fakeplayer.command.followstop.stopped"));
  }
}
