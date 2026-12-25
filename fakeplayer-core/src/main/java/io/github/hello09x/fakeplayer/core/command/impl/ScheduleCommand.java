package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;
import static net.kyori.adventure.text.format.NamedTextColor.RED;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.endlesspixel.fakeplayer.core.manager.AutoScheduleManager;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import java.util.Locale;
import java.util.StringJoiner;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

@Singleton
public class ScheduleCommand extends AbstractCommand {

  private final AutoScheduleManager autoScheduleManager;

  @Inject
  public ScheduleCommand(AutoScheduleManager autoScheduleManager) {
    this.autoScheduleManager = autoScheduleManager;
  }

  public void status(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var status = this.autoScheduleManager.status();
    if (!status.enabled()) {
      LangUtils.send(sender, translatable("fakeplayer.command.schedule.status.disabled", GRAY));
    }
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.schedule.status.mode",
            GRAY,
            text(status.sceneSetting()),
            text(status.resolvedScene()),
            text(status.profile() == null ? "-" : status.profile())));
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.schedule.status.target",
            GRAY,
            text(String.valueOf(status.target())),
            text(String.valueOf(status.scheduled())),
            text(String.valueOf(status.onlineRealPlayers())),
            text(String.format(Locale.ROOT, "%.2f", status.tps()))));
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.schedule.status.cap",
            GRAY,
            text(String.valueOf(status.tpsReduction())),
            text(String.valueOf(status.availableServerSlots())),
            text(String.valueOf(status.intervalSeconds())),
            text(String.valueOf(status.batchSize()))));
  }

  public void scene(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var raw = args.get("scene");
    if (raw == null) {
      return;
    }
    var scene = raw.toString();
    if (!this.autoScheduleManager.setScene(scene)) {
      var joiner = new StringJoiner(", ");
      this.autoScheduleManager.availableScenes().forEach(joiner::add);
      LangUtils.send(
          sender,
          translatable(
              "fakeplayer.command.schedule.scene.invalid",
              RED,
              text(scene),
              text(joiner.toString())));
      return;
    }
    LangUtils.send(
        sender, translatable("fakeplayer.command.schedule.scene.switched", GRAY, text(scene)));
  }

  public void run(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    if (!this.autoScheduleManager.trigger()) {
      LangUtils.send(sender, translatable("fakeplayer.command.schedule.status.disabled", GRAY));
      return;
    }
    LangUtils.send(sender, translatable("fakeplayer.command.schedule.run.triggered", GRAY));
  }
}
