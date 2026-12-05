package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.translatable;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException;
import dev.jorel.commandapi.executors.CommandArguments;
import dev.jorel.commandapi.executors.CommandExecutor;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerAutofishManager;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.jetbrains.annotations.NotNull;

@Singleton
public class ActionCommand extends AbstractCommand {

  private final ActionManager actionManager;
  private final FakeplayerAutofishManager autofishManager;

  @Inject
  public ActionCommand(ActionManager actionManager, FakeplayerAutofishManager autofishManager) {
    this.actionManager = actionManager;
    this.autofishManager = autofishManager;
  }

  public @NotNull CommandExecutor action(
      @NotNull ActionType action, @NotNull ActionSetting setting) {
    return (sender, args) -> action(sender, args, action, setting.clone());
  }

  /** 执行按名称注册的动作（内置或第三方）。 */
  public @NotNull CommandExecutor custom(@NotNull String mode) {
    return (sender, args) -> {
      var name = (String) args.get("action");
      var setting =
          switch (mode) {
            case "continuous" -> ActionSetting.continuous();
            case "interval" -> ActionSetting.interval((int) args.getOptional("ticks").orElse(20));
            case "stop" -> ActionSetting.stop();
            default -> ActionSetting.once();
          };
      var fake = super.getFakeplayer(sender, args);
      try {
        if ("once".equals(mode)) {
          actionManager.executeOnce(fake, name, setting);
        } else {
          actionManager.setAction(fake, name, setting);
        }
      } catch (IllegalArgumentException e) {
        LangUtils.send(sender, translatable("fakeplayer.command.action.error.unknown"));
        return;
      }
      if (!setting.equals(ActionSetting.once()) || sender instanceof ConsoleCommandSender) {
        LangUtils.send(sender, translatable("fakeplayer.command.generic.success"));
      }
    };
  }

  /** 执行动作 */
  public void action(
      @NotNull CommandSender sender,
      @NotNull CommandArguments args,
      @NotNull ActionType action,
      @NotNull ActionSetting setting)
      throws WrapperCommandSyntaxException {
    var fake = super.getFakeplayer(sender, args);
    if (action == ActionType.USE
        && fake.getInventory().getItemInMainHand().getType() == Material.FISHING_ROD
        && autofishManager.isAutofish(fake)) {
      // 如果是自动钓鱼则改为 1 次
      setting = ActionSetting.once();
    }

    actionManager.setAction(fake, action, setting);
    if (!setting.equals(ActionSetting.once()) || sender instanceof ConsoleCommandSender) {
      LangUtils.send(sender, translatable("fakeplayer.command.generic.success"));
    }
  }
}
