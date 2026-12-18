package io.github.hello09x.fakeplayer.core.config;

import java.util.Set;
import org.jetbrains.annotations.NotNull;

/**
 * HTTP 管理接口的具名 API Key。
 *
 * @param name 名称, 仅用于配置与日志识别
 * @param token 鉴权令牌, 通过 {@code Authorization: Bearer <token>} 传递
 * @param endpoints 允许访问的接口名 (对应 {@code http-admin.interface.*} 的键), 包含 {@code "*"} 表示全部
 */
public record HttpApiKey(
    @NotNull String name, @NotNull String token, @NotNull Set<String> endpoints) {

  public boolean allows(@NotNull String endpoint) {
    return this.endpoints.contains("*") || this.endpoints.contains(endpoint);
  }
}
