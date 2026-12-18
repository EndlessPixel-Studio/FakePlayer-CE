package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.translatable;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.executors.CommandExecutor;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.packet.PacketFakeplayerManager;
import io.github.hello09x.fakeplayer.core.packet.PacketFakeplayerManager.SpawnResult;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

/** {@code /fp packet} 命令组：管理只存在于 Tab / 聊天层的假人。 */
@Singleton
public class PacketCommand {

  private final PacketFakeplayerManager manager;

  @Inject
  public PacketCommand(PacketFakeplayerManager manager) {
    this.manager = manager;
  }

  public @NotNull CommandExecutor spawn() {
    return (sender, args) -> {
      var name = (String) args.get("name");
      var result = manager.spawn(sender, name);
      switch (result) {
        case OK -> LangUtils.send(sender, translatable("fakeplayer.packet.spawned"));
        case DISABLED -> LangUtils.send(sender, translatable("fakeplayer.packet.disabled"));
        case UNSUPPORTED -> LangUtils.send(sender, translatable("fakeplayer.packet.unsupported"));
        case INVALID_NAME ->
            LangUtils.send(sender, translatable("fakeplayer.packet.invalid-name"));
        case EXISTS -> LangUtils.send(sender, translatable("fakeplayer.packet.exists"));
        case LIMIT -> LangUtils.send(sender, translatable("fakeplayer.packet.limit"));
      }
    };
  }

  public @NotNull CommandExecutor list() {
    return (sender, args) -> {
      var all = manager.getAll();
      if (all.isEmpty()) {
        LangUtils.send(sender, translatable("fakeplayer.packet.list.empty"));
        return;
      }
      LangUtils.send(sender, translatable("fakeplayer.packet.list.title"));
      for (var fake : all) {
        sender.sendMessage(
            Component.text("- " + fake.name() + " " + fake.uuid()));
      }
    };
  }

  public @NotNull CommandExecutor kick() {
    return (sender, args) -> {
      var name = (String) args.get("name");
      if (manager.remove(name) == null) {
        LangUtils.send(sender, translatable("fakeplayer.packet.not-found"));
        return;
      }
      LangUtils.send(sender, translatable("fakeplayer.packet.kicked"));
    };
  }

  public @NotNull CommandExecutor say() {
    return (sender, args) -> {
      var name = (String) args.get("name");
      var message = (String) args.get("message");
      if (!manager.say(name, message)) {
        LangUtils.send(sender, translatable("fakeplayer.packet.not-found"));
        return;
      }
      LangUtils.send(sender, translatable("fakeplayer.command.generic.success"));
    };
  }
}
