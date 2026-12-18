package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.GOLD;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;
import static net.kyori.adventure.text.format.NamedTextColor.RED;
import static net.kyori.adventure.text.format.NamedTextColor.YELLOW;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.hello09x.devtools.command.exception.HandleCommandException;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.command.Permission;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.util.GotoEscapeUtils;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import io.github.hello09x.fakeplayer.core.util.WalkUtils;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 让假人前往指定坐标 */
@Singleton
public class GotoCommand extends AbstractCommand {

  /** 距离过远通常是误操作 (如少打负号), 直接拒绝 */
  private static final double MAX_DISTANCE = 1024;

  private final ActionManager actionManager;
  private final FakeplayerConfig config;

  @Inject
  public GotoCommand(ActionManager actionManager, FakeplayerConfig config) {
    this.actionManager = actionManager;
    this.config = config;
  }

  @HandleCommandException
  public void goTo(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var input = (Location) args.get("location");
    var fake = getFakeplayer(sender, args);
    var world = fake.getWorld();
    // location 参数的默认世界是发送者所在世界, 统一替换为假人所在世界
    var target = new Location(world, input.getX(), input.getY(), input.getZ());

    if (!WalkUtils.withinHeight(world, target.getY())) {
      LangUtils.send(sender, translatable("fakeplayer.command.goto.error.height", RED));
      return;
    }
    if (!world.getWorldBorder().isInside(target)) {
      LangUtils.send(sender, translatable("fakeplayer.command.goto.error.unreachable", RED));
      return;
    }
    if (target.distance(fake.getLocation()) > MAX_DISTANCE) {
      LangUtils.send(sender, translatable("fakeplayer.command.goto.error.too-far", RED));
      return;
    }

    final boolean allowTeleport =
        config.isGotoUnstuckTeleport() && sender.hasPermission(Permission.gotoTeleport);
    final boolean allowDig =
        config.isGotoUnstuckDig() && sender.hasPermission(Permission.gotoDig);
    final boolean allowUnreachableDig =
        config.isGotoUnreachableDig() && sender.hasPermission(Permission.gotoUnreachableDig);

    if (Platforms.current().isSpigot()) {
      var stand = findStand(fake, target, allowUnreachableDig);
      if (stand == null) {
        LangUtils.send(sender, translatable("fakeplayer.command.goto.error.unreachable", RED));
        return;
      }
      startGoTo(sender, fake, stand, allowTeleport, allowDig, allowUnreachableDig);
    } else {
      Schedulers.callAt(
              Main.getInstance(),
              target,
              () -> WalkUtils.findStandLocation(fake, target.getBlock()))
          .thenAccept(
              initial -> {
                if (initial == null && allowUnreachableDig) {
                  Schedulers.entity(
                      Main.getInstance(),
                      fake,
                      () -> {
                        var stand = findStand(fake, target, true);
                        if (stand == null) {
                          LangUtils.send(
                              sender,
                              translatable("fakeplayer.command.goto.error.unreachable", RED));
                          return;
                        }
                        Schedulers.entity(
                            Main.getInstance(),
                            fake,
                            () ->
                                startGoTo(
                                    sender,
                                    fake,
                                    stand,
                                    allowTeleport,
                                    allowDig,
                                    allowUnreachableDig));
                      });
                  return;
                }
                if (initial == null) {
                  LangUtils.send(
                      sender, translatable("fakeplayer.command.goto.error.unreachable", RED));
                  return;
                }
                Schedulers.entity(
                    Main.getInstance(),
                    fake,
                    () ->
                        startGoTo(
                            sender, fake, initial, allowTeleport, allowDig, allowUnreachableDig));
              });
    }
  }

  private void startGoTo(
      @NotNull CommandSender sender,
      @NotNull Player fake,
      @NotNull Location stand,
      boolean allowTeleport,
      boolean allowDig,
      boolean allowUnreachableDig) {
    var setting = ActionSetting.continuous();
    setting.targetX = stand.getX();
    setting.targetY = stand.getY();
    setting.targetZ = stand.getZ();
    setting.gotoAllowTeleport = allowTeleport;
    setting.gotoAllowDig = allowDig;
    setting.gotoAllowUnreachableDig = allowUnreachableDig;
    actionManager.setAction(fake, ActionType.GOTO, setting);

    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.goto.started",
            YELLOW,
            text(coordinate(stand.getX()), GOLD),
            text(coordinate(stand.getY()), GOLD),
            text(coordinate(stand.getZ()), GOLD)));
  }

  /** 中止正在进行的寻路, 只影响 GOTO, 不影响其它动作 */
  @HandleCommandException
  public void stopGoTo(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = getFakeplayer(sender, args);

    if (!actionManager.hasActiveAction(fake, ActionType.GOTO)) {
      LangUtils.send(sender, translatable("fakeplayer.command.goto.stop.none", GRAY));
      return;
    }

    actionManager.setAction(fake, ActionType.GOTO, ActionSetting.stop());
    LangUtils.send(sender, translatable("fakeplayer.command.generic.success"));
  }

  private @Nullable Location findStand(
      @NotNull Player fake, @NotNull Location target, boolean allowDig) {
    var stand = WalkUtils.findStandLocation(fake, target.getBlock());
    if (stand != null || !allowDig) {
      return stand;
    }
    if (!GotoEscapeUtils.tryDigForStand(fake, target.getBlock())) {
      return null;
    }
    return WalkUtils.findStandLocation(fake, target.getBlock());
  }

  private static String coordinate(double value) {
    return String.format(Locale.ROOT, "%.1f", value);
  }
}
