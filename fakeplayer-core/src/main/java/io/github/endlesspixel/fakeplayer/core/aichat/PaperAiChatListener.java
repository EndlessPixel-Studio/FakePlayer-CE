package io.github.endlesspixel.fakeplayer.core.aichat;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.NotNull;

/** Paper 及其上游分支的聊天监听: 使用 PaperAPI 的 {@link AsyncChatEvent}。 */
@Singleton
public final class PaperAiChatListener implements Listener {

  private final AiChatListener delegate;

  @Inject
  public PaperAiChatListener(AiChatListener delegate) {
    this.delegate = delegate;
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onChat(@NotNull AsyncChatEvent event) {
    if (!this.delegate.isObservingChat()) {
      return;
    }
    var message = PlainTextComponentSerializer.plainText().serialize(event.message());
    this.delegate.onChat(event.getPlayer(), message);
  }
}
