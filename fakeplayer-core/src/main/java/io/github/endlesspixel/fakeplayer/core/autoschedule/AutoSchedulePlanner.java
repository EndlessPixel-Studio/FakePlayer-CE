package io.github.endlesspixel.fakeplayer.core.autoschedule;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 纯 Java 的场景 / 档位解析, 便于在不依赖 Bukkit 的情况下单元测试。 */
public final class AutoSchedulePlanner {

  public static final String AUTO = "auto";
  public static final String DEFAULT_SCENE = "default";

  private final Map<String, AutoScheduleProfile> profiles;
  private final Map<String, AutoScheduleScene> scenes;
  private final String defaultProfile;

  public AutoSchedulePlanner(
      @NotNull Map<String, AutoScheduleProfile> profiles,
      @NotNull Map<String, AutoScheduleScene> scenes,
      @Nullable String defaultProfile) {
    this.profiles = normalizeMap(profiles);
    this.scenes = normalizeSceneMap(scenes);
    this.defaultProfile = normalize(defaultProfile);
  }

  public static @NotNull String normalize(@Nullable String name) {
    return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
  }

  /**
   * 将档位目标数量限制在全局剩余名额与 TPS 降额以内。
   *
   * <p>TPS 降额只用于压低目标, 不会把目标抬高到 minimumCount 以上; availableSlots 小于 0 按 0 处理。
   */
  public static int applyCaps(int target, int availableSlots, int tpsReduction, int minimumCount) {
    var result = Math.min(Math.max(0, target), Math.max(0, availableSlots));
    if (tpsReduction > 0) {
      result = Math.min(result, Math.max(Math.max(0, minimumCount), result - tpsReduction));
    }
    return Math.max(0, result);
  }

  public boolean hasScene(@Nullable String name) {
    var key = normalize(name);
    return !key.isEmpty() && scenes.containsKey(key);
  }

  public @NotNull AutoSchedulePlan resolve(
      @Nullable String requestedScene,
      @NotNull LocalTime time,
      @NotNull DayOfWeek day,
      int onlinePlayers,
      double tps) {
    var requested = normalize(requestedScene);
    if (!requested.equals(AUTO) && !requested.isEmpty()) {
      var scene = scenes.get(requested);
      if (scene != null) {
        var profile = profiles.get(scene.profile());
        if (profile != null) {
          return new AutoSchedulePlan(scene.name(), profile);
        }
      }
    } else {
      for (var scene : scenes.values()) {
        if (!scene.matches(time, day, onlinePlayers, tps)) {
          continue;
        }
        var profile = profiles.get(scene.profile());
        if (profile != null) {
          return new AutoSchedulePlan(scene.name(), profile);
        }
      }
    }
    var fallback = profiles.get(defaultProfile);
    if (fallback == null && !profiles.isEmpty()) {
      fallback = profiles.values().iterator().next();
    }
    return new AutoSchedulePlan(DEFAULT_SCENE, fallback);
  }

  private static Map<String, AutoScheduleProfile> normalizeMap(
      Map<String, AutoScheduleProfile> source) {
    var result = new LinkedHashMap<String, AutoScheduleProfile>();
    source.forEach(
        (name, profile) -> {
          var key = normalize(name);
          if (!key.isEmpty() && profile != null) {
            result.putIfAbsent(key, profile);
          }
        });
    return result;
  }

  private static Map<String, AutoScheduleScene> normalizeSceneMap(
      Map<String, AutoScheduleScene> source) {
    var result = new LinkedHashMap<String, AutoScheduleScene>();
    source.forEach(
        (name, scene) -> {
          var key = normalize(name);
          if (!key.isEmpty() && scene != null) {
            result.putIfAbsent(key, scene);
          }
        });
    return result;
  }
}
