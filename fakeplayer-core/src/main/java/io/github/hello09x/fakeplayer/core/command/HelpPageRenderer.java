package io.github.hello09x.fakeplayer.core.command;

import static net.kyori.adventure.text.Component.*;
import static net.kyori.adventure.text.event.ClickEvent.runCommand;
import static net.kyori.adventure.text.event.ClickEvent.suggestCommand;
import static net.kyori.adventure.text.format.NamedTextColor.*;

import dev.jorel.commandapi.CommandAPICommand;
import io.github.hello09x.devtools.command.Page;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 帮助列表与详情的渲染。 */
final class HelpPageRenderer {

  private final CommandHelpLocalizer localizer;

  HelpPageRenderer(@NotNull CommandHelpLocalizer localizer) {
    this.localizer = localizer;
  }

  void showList(
      @NotNull CommandSender sender,
      @NotNull List<CommandHelpGenerator.Usage> usages,
      @NotNull Component headline,
      @NotNull String path,
      int page,
      int size) {
    var safePage = Math.max(1, page);
    var safeSize = Math.max(1, size);
    var allowed =
        usages.stream().filter(usage -> HelpCommandPaths.canUse(sender, usage.command())).toList();
    LangUtils.send(
        sender,
        Page.of(allowed, safePage, safeSize)
            .asComponent(
                headline,
                usage -> {
                  var row = textOfChildren(text("- "), usage.component());
                  var fullName = HelpCommandPaths.child(path, usage.command().getName());
                  var hasChildren =
                      usage.command().getSubcommands().stream()
                          .anyMatch(sub -> !HelpCommandPaths.isHelpSubcommand(sub));
                  if (hasChildren) {
                    // 有子命令的命令必然存在 help, 可直接跳转
                    var more = "/" + fullName + " help";
                    return row.append(text(" " + more, DARK_GRAY).clickEvent(runCommand(more)));
                  }
                  return row.append(
                      text(" /" + fullName, DARK_GRAY).clickEvent(suggestCommand("/" + fullName)));
                },
                i -> "/" + path + " help " + i + " " + safeSize));
  }

  void showDetail(
      @NotNull CommandSender sender,
      @NotNull CommandAPICommand command,
      @NotNull String path,
      @NotNull String[] parts) {
    var current = command;
    var fullPath = new StringBuilder(path);
    for (var part : parts) {
      var next =
          current.getSubcommands().stream()
              .filter(sub -> HelpCommandPaths.matches(sub, part))
              .findFirst()
              .orElse(null);
      if (next == null || !HelpCommandPaths.canUse(sender, next)) {
        LangUtils.send(
            sender,
            textOfChildren(
                translatable("fakeplayer.command.help.unknown", RED), space(), text(part, WHITE)));
        return;
      }
      current = next;
      fullPath.append(' ').append(current.getName());
    }
    LangUtils.send(sender, renderDetail(current, fullPath.toString(), sender));
  }

  @NotNull
  Component renderDetail(
      @NotNull CommandAPICommand command, @NotNull String fullPath, @NotNull CommandSender sender) {
    var lines = new ArrayList<Component>();
    lines.add(headline(fullPath));

    var description = command.getShortDescription();
    if (description != null && !description.isEmpty()) {
      lines.add(describe(description));
    }
    var fullDescription = command.getFullDescription();
    if (fullDescription != null
        && !fullDescription.isEmpty()
        && !fullDescription.equals(description)) {
      lines.add(describe(fullDescription).color(GRAY));
    }

    var usage = usageOf(command, fullPath);
    if (usage != null) {
      lines.add(usage);
    }

    var aliases = command.getAliases();
    if (aliases != null && aliases.length > 0) {
      lines.add(
          textOfChildren(
              translatable("fakeplayer.command.help.aliases", GRAY),
              space(),
              text(String.join(", ", aliases), WHITE)));
    }

    var visible =
        command.getSubcommands().stream()
            .filter(sub -> !HelpCommandPaths.isHelpSubcommand(sub))
            .filter(sub -> HelpCommandPaths.canUse(sender, sub))
            .toList();
    if (!visible.isEmpty()) {
      var line = textOfChildren(translatable("fakeplayer.command.help.subcommands", GRAY), space());
      for (var i = 0; i < visible.size(); i++) {
        if (i > 0) {
          line = line.append(text(", ", GRAY));
        }
        var sub = visible.get(i);
        line =
            line.append(
                text(sub.getName(), GOLD)
                    .clickEvent(suggestCommand("/" + fullPath + " " + sub.getName())));
      }
      lines.add(line);
    }

    return joinLines(lines);
  }

  // 优先复用手写 help 的文案 (如 fakeplayer.command.say.help), 其次显式 usage, 最后按参数拼装
  private @Nullable Component usageOf(
      @NotNull CommandAPICommand command, @NotNull String fullPath) {
    var handWritten =
        command.getSubcommands().stream()
            .filter(HelpCommandPaths::isHelpSubcommand)
            .map(CommandAPICommand::getShortDescription)
            .filter(desc -> isUsageKey(desc, localizer))
            .findFirst()
            .orElse(null);
    if (handWritten != null) {
      return describe(handWritten);
    }

    var explicit = command.getUsage();
    if (explicit != null && explicit.length > 0 && !explicit[0].isBlank()) {
      return text("/" + fullPath + " " + String.join(" ", explicit), WHITE);
    }

    var arguments = command.getArguments();
    if (arguments != null && !arguments.isEmpty()) {
      var sb = new StringBuilder("/").append(fullPath);
      for (var argument : arguments) {
        sb.append(" <").append(argument.getNodeName()).append('>');
      }
      return text(sb.toString(), WHITE);
    }

    if (!command.getSubcommands().isEmpty()) {
      return text("/" + fullPath + " <subcommand>", WHITE);
    }
    return text("/" + fullPath, WHITE);
  }

  /**
   * 判断一个 help 子命令的短描述是否是「手写用法文案」。
   *
   * <p>手写 help 的短描述是消息文件里的键 (如 {@code fakeplayer.command.say.help}); 自动生成的 help 子命令短描述是 {@code
   * translate("fakeplayer.command.help.description")} 的结果, 即已翻译好的普通文本 ("Show command help")。
   * 只有前者才能当用法显示, 否则详情帮助会把 "显示命令帮助" 当成命令用法。
   */
  static boolean isUsageKey(@Nullable String desc, @NotNull CommandHelpLocalizer localizer) {
    return desc != null && localizer.isKey(desc);
  }

  /** 帮助文案在消息文件里是键, 保留成可翻译组件才能按玩家语言渲染; 已经写死的文案原样输出 */
  @NotNull
  Component describe(@NotNull String raw) {
    return localizer.isKey(raw) ? translatable(raw) : text(raw, WHITE);
  }

  private static @NotNull Component joinLines(@NotNull List<Component> lines) {
    var result = lines.get(0);
    for (var i = 1; i < lines.size(); i++) {
      result = result.append(newline()).append(lines.get(i));
    }
    return result;
  }

  static @NotNull Component headline(@NotNull String path) {
    return textOfChildren(
        text("---------- ", YELLOW), text(path, WHITE), text(" ----------", YELLOW));
  }
}
