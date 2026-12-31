package io.github.hello09x.fakeplayer.core.config;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.jetbrains.annotations.NotNull;

/**
 * HTTP 管理接口的具名 API Key。
 *
 * @param name 名称, 仅用于配置与日志识别
 * @param token 鉴权令牌, 通过 {@code Authorization: Bearer <token>} 传递
 * @param endpoints 允许访问的接口名 (对应 {@code http-admin.interface.*} 的键), 包含 {@code "*"} 表示全部
 * @param blockedPlayers 该 Key 额外禁止访问的假人名称 (小写); 与全局 http-admin.blocked-players 取并集
 */
public record HttpApiKey(
    @NotNull String name,
    @NotNull String token,
    @NotNull Set<String> endpoints,
    @NotNull Set<String> blockedPlayers) {

  public HttpApiKey(@NotNull String name, @NotNull String token, @NotNull Set<String> endpoints) {
    this(name, token, endpoints, Set.of());
  }

  public HttpApiKey {
    endpoints = Set.copyOf(endpoints);
    blockedPlayers =
        blockedPlayers.stream()
            .filter(value -> value != null && !value.isBlank())
            .map(value -> value.trim().toLowerCase(Locale.ROOT))
            .collect(Collectors.toUnmodifiableSet());
  }

  public boolean allows(@NotNull String endpoint) {
    return this.endpoints.contains("*") || this.endpoints.contains(endpoint);
  }

  public boolean blocksPlayer(@NotNull String playerName) {
    return this.blockedPlayers.contains(playerName.trim().toLowerCase(Locale.ROOT));
  }
}
