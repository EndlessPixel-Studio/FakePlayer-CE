package io.github.hello09x.fakeplayer.core.packet;

import java.util.UUID;
import org.jetbrains.annotations.NotNull;

/** 只存在于 Tab / 聊天层的假人，没有服务端实体。 */
public record PacketFakeplayer(
    @NotNull String name, @NotNull UUID uuid, @NotNull String creatorName, int latency) {}
