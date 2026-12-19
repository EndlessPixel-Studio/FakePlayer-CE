package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.GOLD;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.CommandAPI;
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatCorpusStore;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.hello09x.devtools.core.utils.ComponentUtils;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import java.util.Objects;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Singleton
public class AiChatCommand extends AbstractCommand {

  private final AiChatManager aiChat;

  private final AiChatConfig aiChatConfig;

  private final AiChatCorpusStore corpusStore;

  @Inject
  public AiChatCommand(
      AiChatManager aiChat, AiChatConfig aiChatConfig, AiChatCorpusStore corpusStore) {
    this.aiChat = aiChat;
    this.aiChatConfig = aiChatConfig;
    this.corpusStore = corpusStore;
  }

  /** 发一句到公共聊天 */
  public void publicOnce(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = this.readyFakeplayer(sender, args);
    this.aiChat.say(fake, null);
    LangUtils.send(sender, translatable("fakeplayer.command.generic.success", GRAY));
  }

  /** 发一句给指定玩家 */
  public void privateOnce(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = this.readyFakeplayer(sender, args);
    this.aiChat.say(fake, this.getTarget(args));
    LangUtils.send(sender, translatable("fakeplayer.command.generic.success", GRAY));
  }

  public void publicContinuous(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    this.checkContinuous(sender);
    var fake = this.readyFakeplayer(sender, args);
    this.aiChat.start(fake, null, getInterval(args));
    LangUtils.send(sender, translatable("fakeplayer.command.aichat.started", GRAY));
  }

  public void privateContinuous(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    this.checkContinuous(sender);
    var fake = this.readyFakeplayer(sender, args);
    this.aiChat.start(fake, this.getTarget(args), getInterval(args));
    LangUtils.send(sender, translatable("fakeplayer.command.aichat.started", GRAY));
  }

  public void stop(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = super.getFakeplayer(sender, args);
    if (this.aiChat.stop(fake)) {
      LangUtils.send(sender, translatable("fakeplayer.command.aichat.stopped", GRAY));
    } else {
      LangUtils.send(sender, translatable("fakeplayer.command.aichat.not-running", GRAY));
    }
  }

  /** 查看当前模型, 或由管理员切换到配置中已有的模型 */
  public void model(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var name = args.getOptional("model").map(String.class::cast).orElse(null);
    if (name == null) {
      var active = this.aiChatConfig.resolveActiveModel();
      var current = active == null ? "-" : active.name();
      LangUtils.send(
          sender,
          translatable(
              "fakeplayer.command.aichat.model.current",
              GRAY,
              text(current, GOLD),
              text(String.join(", ", this.aiChatConfig.getModelNames()), GOLD)));
      return;
    }
    if (!this.aiChatConfig.selectModel(name)) {
      throw CommandAPI.failWithString(
          ComponentUtils.toString(
              translatable("fakeplayer.command.aichat.model.error.unknown", text(name, GOLD)),
              LangUtils.getLocale(sender)));
    }
    LangUtils.send(
        sender, translatable("fakeplayer.command.aichat.model.set", GRAY, text(name, GOLD)));
  }

  /** 查看已沉淀的语料统计 */
  public void corpusStats(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var stats = this.corpusStore.stats();
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.aichat.corpus.stats",
            GRAY,
            text(String.valueOf(stats.rawLines()), GOLD),
            text(String.valueOf(stats.summaries()), GOLD),
            text(String.valueOf(stats.characters()), GOLD)));
  }

  /** 清空所有已学语料与待总结原文 */
  public void corpusClear(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var before = this.corpusStore.stats();
    this.corpusStore.clear();
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.aichat.corpus.cleared",
            GRAY,
            text(String.valueOf(before.rawLines() + before.summaries()), GOLD)));
  }

  private @NotNull Player readyFakeplayer(
      @NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    if (!this.aiChatConfig.isEnabled()) {
      throw this.fail(sender, "fakeplayer.command.aichat.error.disabled");
    }
    var active = this.aiChatConfig.resolveActiveModel();
    if (active == null || active.resolveApiKey() == null) {
      throw this.fail(sender, "fakeplayer.command.aichat.error.missing-api-key");
    }
    return super.getFakeplayer(sender, args);
  }

  private void checkContinuous(@NotNull CommandSender sender) throws WrapperCommandSyntaxException {
    if (!this.aiChatConfig.isAllowContinuous()) {
      throw this.fail(sender, "fakeplayer.command.aichat.error.continuous-disabled");
    }
  }

  private @NotNull Player getTarget(@NotNull CommandArguments args) {
    return Objects.requireNonNull((Player) args.get("target"));
  }

  private static @Nullable Integer getInterval(@NotNull CommandArguments args) {
    return args.getOptional("ticks").map(value -> ((Number) value).intValue()).orElse(null);
  }

  private @NotNull WrapperCommandSyntaxException fail(
      @NotNull CommandSender sender, @NotNull String key) {
    return CommandAPI.failWithString(
        ComponentUtils.toString(translatable(key), LangUtils.getLocale(sender)));
  }
}
