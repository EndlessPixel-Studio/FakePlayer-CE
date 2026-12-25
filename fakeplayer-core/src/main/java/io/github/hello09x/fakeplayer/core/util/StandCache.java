package io.github.hello09x.fakeplayer.core.util;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.LongSupplier;

/**
 * 短期负结果缓存: 记录「目标周围无落点」的时间戳, 避免多个假人重复扫描同一片区域。
 *
 * <p>容量满时优先淘汰已过期的条目, 只有全部条目都未过期时才整体清空, 防止一次写入把仍然有效的缓存全部抹掉。
 */
final class StandCache<K> {

  private final ConcurrentMap<K, Long> entries = new ConcurrentHashMap<>();

  private final long ttlMillis;

  private final int maxEntries;

  private final LongSupplier nowMillis;

  StandCache(long ttlMillis, int maxEntries, LongSupplier nowMillis) {
    this.ttlMillis = ttlMillis;
    this.maxEntries = maxEntries;
    this.nowMillis = nowMillis;
  }

  /** 是否在有效期内缓存了「无落点」结果; 过期时顺带移除该条目。 */
  boolean contains(K key) {
    var cachedAt = this.entries.get(key);
    if (cachedAt == null) {
      return false;
    }
    if (this.nowMillis.getAsLong() - cachedAt < this.ttlMillis) {
      return true;
    }
    this.entries.remove(key, cachedAt);
    return false;
  }

  /** 记录一次「无落点」结果。 */
  void put(K key) {
    if (this.entries.size() >= this.maxEntries) {
      var now = this.nowMillis.getAsLong();
      this.entries.entrySet().removeIf(entry -> now - entry.getValue() >= this.ttlMillis);
      if (this.entries.size() >= this.maxEntries) {
        this.entries.clear();
      }
    }
    this.entries.put(key, this.nowMillis.getAsLong());
  }

  int size() {
    return this.entries.size();
  }
}
