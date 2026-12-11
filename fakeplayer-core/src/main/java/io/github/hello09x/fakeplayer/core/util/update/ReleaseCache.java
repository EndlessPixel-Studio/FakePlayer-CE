package io.github.hello09x.fakeplayer.core.util.update;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.jetbrains.annotations.NotNull;

/**
 * 带 TTL 的发布信息缓存, 供所有 {@link UpdateChecker} 实例共享。
 *
 * <p>命令层每次都会 new 一个 {@code UpdateChecker}, 所以缓存必须是静态共享的, 否则一次命令里 {@code check} / {@code downloads}
 * / {@code changelog} 各自请求一遍 GitHub。
 */
final class ReleaseCache {

  @FunctionalInterface
  interface Loader {
    @NotNull
    Release load() throws IOException;
  }

  private record Entry(@NotNull Release release, long expiresAtMillis) {}

  private final Clock clock;

  private final Duration ttl;

  private final Map<String, Entry> entries = new HashMap<>();

  ReleaseCache(@NotNull Clock clock, @NotNull Duration ttl) {
    this.clock = clock;
    this.ttl = ttl;
  }

  /** 命中未过期的缓存时直接返回, 否则加载并覆盖。 */
  public synchronized @NotNull Release get(@NotNull String key, @NotNull Loader loader)
      throws IOException {
    var now = this.clock.millis();
    var hit = this.entries.get(key);
    if (hit != null && now < hit.expiresAtMillis()) {
      return hit.release();
    }
    var release = loader.load();
    this.entries.put(key, new Entry(release, now + this.ttl.toMillis()));
    return release;
  }

  /** 让指定 key 的下一次读取强制回源。 */
  public synchronized void invalidate(@NotNull String key) {
    this.entries.remove(key);
  }
}
