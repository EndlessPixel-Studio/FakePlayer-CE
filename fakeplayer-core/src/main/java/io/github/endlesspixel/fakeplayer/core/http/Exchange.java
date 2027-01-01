package io.github.endlesspixel.fakeplayer.core.http;

import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 管理接口用到的最小请求/响应抽象。
 *
 * <p>具体实现由 HTTP 服务器适配 (见 {@link UndertowExchange}), 这样 handler 不再绑定某个服务器的 API。
 */
public interface Exchange {

  @NotNull
  String getRequestMethod();

  @NotNull
  URI getRequestURI();

  /** 原始未解码查询串; 默认从 URI 读取, 底层服务器能直接给出原始串时应覆盖以避免解析异常。 */
  default @Nullable String getRawQuery() {
    var uri = getRequestURI();
    return uri != null ? uri.getRawQuery() : null;
  }

  /** 按原始查询串单次解码后的参数表, 实现可缓存以避免同一请求内反复 split 与 decode。 */
  default @NotNull Map<String, List<String>> getQueryParameters() {
    return HttpSupport.parseQuery(getRawQuery());
  }

  @Nullable
  String getRequestHeader(@NotNull String name);

  /** 鉴权通过后由 HTTP 入口写入的 API Key, 供 handler 检查该 Key 的假人黑名单。 */
  default void setApiKey(@Nullable HttpApiKey apiKey) {}

  default @Nullable HttpApiKey getApiKey() {
    return null;
  }

  @Nullable
  InetSocketAddress getRemoteAddress();

  void addResponseHeader(@NotNull String name, @NotNull String value);

  /** 写入状态码与 Content-Length; length 为负时交给服务器决定 (分块传输) */
  void sendResponseHeaders(int status, long contentLength) throws IOException;

  @NotNull
  OutputStream getResponseBody() throws IOException;

  /** 底层连接是否仍然打开; SSE 长连接用于尽快发现客户端断开。 */
  default boolean isConnectionOpen() {
    return true;
  }

  void close();
}
