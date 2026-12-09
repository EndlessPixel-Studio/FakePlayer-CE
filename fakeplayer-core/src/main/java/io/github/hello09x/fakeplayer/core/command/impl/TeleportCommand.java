package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.RED;

import com.google.inject.Singleton;
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.hello09x.devtools.core.utils.EntityUtils;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

@Singleton
public class TeleportCommand extends AbstractCommand {

  /** 传送到假人 */
  public void tp(@NotNull Player sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = getFakeplayer(sender, args);
    if (Platforms.current().isSpigot()) {
      this.teleport(sender, sender, fake.getLocation());
      return;
    }
    Schedulers.callEntity(Main.getInstance(), fake, () -> fake.getLocation())
        .thenAccept(target -> this.teleport(sender, sender, target));
  }

  /** 将假人传送过来 */
  public void tphere(@NotNull Player sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = getFakeplayer(sender, args);
    this.teleport(sender, fake, sender.getLocation());
  }

  /**
   * 与假人交换位置。
   *
   * <p>Note: On Paper/Folia, the two {@code teleportAsync} calls complete independently, so a
   * transient intermediate state may exist between the two entity teleports.
   */
  public void tps(@NotNull Player sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = getFakeplayer(sender, args);

    var l1 = sender.getLocation();
    if (Platforms.current().isSpigot()) {
      var l2 = fake.getLocation();
      EntityUtils.teleportAndSound(fake, l1);
      EntityUtils.teleportAndSound(sender, l2);
      return;
    }
    Schedulers.callEntity(Main.getInstance(), fake, () -> fake.getLocation())
        .thenAccept(
            l2 -> {
              this.teleport(sender, fake, l1);
              this.teleport(sender, sender, l2);
            });
  }

  private void teleport(
      @NotNull CommandSender sender, @NotNull Player from, @NotNull Location target) {
    if (Platforms.current().isSpigot()) {
      if (!EntityUtils.teleportAndSound(from, target)) {
        LangUtils.send(sender, translatable("fakeplayer.command.teleport.error.canceled", RED));
      }
      return;
    }
    var dest = target.clone();
    from.teleportAsync(dest)
        .whenComplete(
            (success, error) -> {
              if (error != null || !Boolean.TRUE.equals(success)) {
                LangUtils.send(
                    sender, translatable("fakeplayer.command.teleport.error.canceled", RED));
                return;
              }
              var world = dest.getWorld();
              if (world != null) {
                Schedulers.at(
                    Main.getInstance(),
                    dest,
                    () -> world.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1F, 1F));
              }
            });
  }
}
