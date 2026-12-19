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

  private final AiChatConfig config;

  @Inject
  public AiChatListener(AiChatManager aiChatManager, AiChatConfig config) {
    this.aiChatManager = aiChatManager;
    this.config = config;
  }

  /** 没有开启自动接话、语料学习或最近聊天上下文时完全不需要解析聊天内容 */
  public boolean isObservingChat() {
    return this.config.isChatObserved();
  }

  /** 平台中立的聊天处理入口, 由各平台事件监听器调用。 */
  public void onChat(@NotNull Player player, @NotNull String message) {
    if (!this.isObservingChat()) {
      return;
    }
    message = message.trim();
    if (message.isEmpty()) {
      return;
    }
    this.aiChatManager.onPlayerChat(player, message);
  }
}
