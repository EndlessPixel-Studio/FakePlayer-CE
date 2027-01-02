package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.GOLD;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.endlesspixel.fakeplayer.core.audit.AuditLogService;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

/** /fp audit recent [limit]：查看最近的审计日志。 */
@Singleton
public class AuditCommand {

  private static final int DEFAULT_LIMIT = 20;
  private static final int MAX_LIMIT = 200;
  private static final int MAX_LINE_LENGTH = 512;

  private final AuditLogService audit;

  @Inject
  public AuditCommand(AuditLogService audit) {
    this.audit = audit;
  }

  public void recent(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var raw = args.get("limit");
    int limit = DEFAULT_LIMIT;
    if (raw instanceof Number number) {
      limit = number.intValue();
    } else if (raw instanceof String string && !string.isBlank()) {
      try {
        limit = Integer.parseInt(string.trim());
      } catch (NumberFormatException ignored) {
      }
    }
    limit = Math.max(1, Math.min(MAX_LIMIT, limit));
    var lines = audit.recent(limit);
    if (lines.isEmpty()) {
      LangUtils.send(sender, translatable("fakeplayer.command.audit.empty", GRAY));
      return;
    }
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.audit.header", GRAY, text(String.valueOf(lines.size()), GOLD)));
    for (var line : lines) {
      var display =
          line.length() > MAX_LINE_LENGTH ? line.substring(0, MAX_LINE_LENGTH) + "..." : line;
      LangUtils.send(sender, text(display, GRAY));
    }
  }
}
