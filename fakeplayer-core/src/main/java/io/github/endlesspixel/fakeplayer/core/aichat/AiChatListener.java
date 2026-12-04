package io.github.endlesspixel.fakeplayer.core.aichat;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * 收集公共聊天, 供 AI 接话时参考。
 *
 * <p>本类刻意不引用任何 Paper-only 事件类型: 事件监听由平台子类 {@code PaperAiChatListener} (AsyncChatEvent) / {@code
 * SpigotAiChatListener} (AsyncPlayerChatEvent) 承担, 由 {@code Main} 按当前平台注册。这里只保留平台中立的聊天处理入口。
 */
@Singleton
public class AiChatListener {

  private final AiChatManager aiChatManager;

  @Inject
  public AiChatListener(AiChatManager aiChatManager) {
    this.aiChatManager = aiChatManager;
  }

  /** 平台中立的聊天处理入口, 由各平台事件监听器调用。 */
  public void onChat(@NotNull Player player, @NotNull String message) {
    message = message.trim();
    if (message.isEmpty()) {
      return;
    }
    this.aiChatManager.onPlayerChat(player, message);
  }
}
