package io.github.endlesspixel.fakeplayer.core.http;

import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** HTTP 管理接口的令牌校验与接口白名单检查 (#230) */
public final class HttpAdminAuth {

  /** 旧的单一 token 在内部按全权限 Key 处理 */
  private static final String LEGACY_KEY_NAME = "token";

  private final List<HttpApiKey> keys;

  public HttpAdminAuth(@Nullable String legacyToken, @NotNull List<HttpApiKey> namedKeys) {
    var all = new ArrayList<HttpApiKey>();
    if (legacyToken != null && !legacyToken.isBlank()) {
      all.add(new HttpApiKey(LEGACY_KEY_NAME, legacyToken, Set.of("*")));
    }
    all.addAll(namedKeys);
    this.keys = List.copyOf(all);
  }

  /**
   * 解析 Authorization 头并返回命中的 Key。
   *
   * @param authorization Authorization 请求头
   * @return 命中的 Key; 令牌缺失、格式错误或没有匹配时返回 {@code null}
   */
  public @Nullable HttpApiKey authenticate(@Nullable String authorization) {
    if (authorization == null || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
      return null;
    }
    return authenticateToken(authorization.substring(7).trim());
  }

  /**
   * 直接校验裸令牌, 供浏览器 EventSource 使用的 {@code ?token=} 查询参数。
   *
   * @param token 裸令牌
   * @return 命中的 Key; 令牌缺失或没有匹配时返回 {@code null}
   */
  public @Nullable HttpApiKey authenticateToken(@Nullable String token) {
    if (token == null || token.isEmpty()) {
      return null;
    }
    var providedBytes = token.getBytes(StandardCharsets.UTF_8);
    HttpApiKey matched = null;
    for (var key : this.keys) {
      if (MessageDigest.isEqual(key.token().getBytes(StandardCharsets.UTF_8), providedBytes)) {
        matched = key;
      }
    }
    return matched;
  }
}
