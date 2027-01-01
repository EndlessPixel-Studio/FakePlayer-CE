package io.github.endlesspixel.fakeplayer.core.http;

import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import io.undertow.server.HttpServerExchange;
import io.undertow.util.HttpString;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Undertow 适配; 只在 blocking handler 中使用, 读写流会阻塞工作线程 */
final class UndertowExchange implements Exchange {

  private final HttpServerExchange exchange;

  private volatile URI requestUri;
  private volatile Map<String, List<String>> queryParameters;
  private volatile HttpApiKey apiKey;

  UndertowExchange(@NotNull HttpServerExchange exchange) {
    this.exchange = exchange;
  }

  @Override
  public @NotNull String getRequestMethod() {
    return this.exchange.getRequestMethod().toString();
  }

  @Override
  public @NotNull URI getRequestURI() {
    var cached = this.requestUri;
    if (cached != null) {
      return cached;
    }
    URI parsed;
    try {
      parsed = URI.create(this.exchange.getRequestURI());
    } catch (IllegalArgumentException e) {
      // 查询串里带裸 % 等非法 URI 字符时 URI.create 会抛异常, 不能让请求直接断开而拿不到 HTTP 响应
      try {
        parsed =
            new URI(
                "http", null, this.exchange.getRequestPath(), this.exchange.getQueryString(), null);
      } catch (URISyntaxException ex) {
        parsed = URI.create("http://localhost/");
      }
    }
    this.requestUri = parsed;
    return parsed;
  }

  @Override
  public @Nullable String getRawQuery() {
    return this.exchange.getQueryString();
  }

  @Override
  public @NotNull Map<String, List<String>> getQueryParameters() {
    var cached = this.queryParameters;
    if (cached != null) {
      return cached;
    }
    var parsed = HttpSupport.parseQuery(getRawQuery());
    this.queryParameters = parsed;
    return parsed;
  }

  @Override
  public @Nullable String getRequestHeader(@NotNull String name) {
    return this.exchange.getRequestHeaders().getFirst(name);
  }

  @Override
  public void setApiKey(@Nullable HttpApiKey apiKey) {
    this.apiKey = apiKey;
  }

  @Override
  public @Nullable HttpApiKey getApiKey() {
    return this.apiKey;
  }

  @Override
  public @Nullable InetSocketAddress getRemoteAddress() {
    return this.exchange.getSourceAddress();
  }

  @Override
  public void addResponseHeader(@NotNull String name, @NotNull String value) {
    this.exchange.getResponseHeaders().put(new HttpString(name), value);
  }

  @Override
  public void sendResponseHeaders(int status, long contentLength) {
    this.exchange.setStatusCode(status);
    if (contentLength >= 0) {
      this.exchange.setResponseContentLength(contentLength);
    }
  }

  @Override
  public @NotNull OutputStream getResponseBody() throws IOException {
    return this.exchange.getOutputStream();
  }

  @Override
  public boolean isConnectionOpen() {
    return this.exchange.getConnection().isOpen();
  }

  @Override
  public void close() {
    this.exchange.endExchange();
  }
}
