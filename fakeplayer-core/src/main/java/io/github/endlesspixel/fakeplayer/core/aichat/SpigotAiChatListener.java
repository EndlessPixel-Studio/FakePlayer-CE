package io.github.endlesspixel.fakeplayer.core.aichat;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.jetbrains.annotations.NotNull;

/** 原版 Spigot 的聊天监听: 使用 Bukkit 的 {@link AsyncPlayerChatEvent}。 */
@Singleton
public final class SpigotAiChatListener implements Listener {

  private final AiChatListener delegate;

  @Inject
  public SpigotAiChatListener(AiChatListener delegate) {
    this.delegate = delegate;
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onChat(@NotNull AsyncPlayerChatEvent event) {
    if (!this.delegate.isObservingChat()) {
      return;
    }
    this.delegate.onChat(event.getPlayer(), event.getMessage());
  }
}
