package io.github.endlesspixel.fakeplayer.core.aichat;

import org.jetbrains.annotations.NotNull;

/** 一次对话补全的结果与 OpenAI 兼容接口返回的 token 用量。 */
public record AiChatCompletion(
    @NotNull String content, long promptTokens, long completionTokens) {}
