package io.github.hello09x.fakeplayer.core.util;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 读取 Leaf 通过 {@code -D} 暴露的启动开关，供诊断与兼容性提示使用。 */
public final class LeafFlags {

  private static final String PREFIX = "Leaf.";

  private static final List<String> FLAGS =
      List.of(
          "enableFMA",
          "disable-vanilla-profiler",
          "disable-vanilla-debug-feature",
          "enable-io-uring",
          "linear-v2-read-only",
          "enable-base64coder-warning");

  private LeafFlags() {}

  public static boolean isLinearV2ReadOnly() {
    return get("linear-v2-read-only");
  }

  public static Map<String, Object> snapshot() {
    var flags = new LinkedHashMap<String, Object>();
    for (var name : FLAGS) {
      flags.put(name, get(name));
    }
    return flags;
  }

  private static boolean get(String name) {
    return Boolean.getBoolean(PREFIX + name);
  }
}
