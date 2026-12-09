package io.github.hello09x.fakeplayer.api.util;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 用 SNBT 覆盖玩家存档, 反射实现以免 api/core 依赖 NMS 类型。 */
public final class NbtApply {

  private static final String TAG_PARSER = "net.minecraft.nbt.TagParser";
  private static final String COMPOUND_TAG = "net.minecraft.nbt.CompoundTag";
  private static final String[] PARSE_METHODS = {"parseCompoundFully", "parseTag", "parse"};
  private static final int MAX_CACHED_TAGS = 16;

  private static final Map<String, Object> parsedCache =
      new LinkedHashMap<>(MAX_CACHED_TAGS, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Object> eldest) {
          return this.size() > MAX_CACHED_TAGS;
        }
      };

  private static volatile Class<?> compoundClass;
  private static volatile Constructor<?> compoundConstructor;
  private static volatile Method mergeMethod;
  private static volatile Method parseMethod;

  private NbtApply() {}

  /**
   * 检查 SNBT 是否可解析, 结果会进入解析缓存供后续生成复用。
   *
   * @param snbt 要检查的 SNBT
   */
  public static void validate(@NotNull String snbt) {
    if (snbt.isBlank()) {
      return;
    }
    try {
      // 与 merge 用同一套校验: 不仅要能解析, 还必须是 compound。
      // 只检查能否解析会让 [1,2,3] / 123 这类非 compound 通过命令校验,
      // 直到真正生成时在 merge 里抛错, 脱离命令的异常处理路径。
      init();
      var parsed = parseCached(snbt);
      requireCompound(parsed);
    } catch (InvocationTargetException e) {
      var cause = e.getCause();
      throw new IllegalArgumentException("无法解析 NBT: " + cause.getMessage(), cause);
    } catch (ReflectiveOperationException e) {
      throw new IllegalArgumentException("无法应用 NBT: " + e.getMessage(), e);
    }
  }

  /** 校验解析结果是 compound, 否则抛出与 merge 一致的异常 */
  private static void requireCompound(@NotNull Object parsed) {
    if (!compoundClass.isInstance(parsed)) {
      throw new IllegalArgumentException("SNBT 必须是一个 compound");
    }
  }

  /**
   * 把 SNBT 合并到已有玩家档案中, 同名字段由 SNBT 覆盖。
   *
   * @param saved 已读出的玩家档案, 允许为 null
   * @param snbt 要应用的 SNBT, 为空时原样返回
   * @return 合并后的 CompoundTag (NMS 对象)
   */
  public static @Nullable Object merge(@Nullable Object saved, @Nullable String snbt) {
    if (snbt == null || snbt.isBlank()) {
      return saved;
    }

    try {
      init();
      var parsed = parseCached(snbt);
      requireCompound(parsed);

      var result = saved == null ? compoundConstructor.newInstance() : saved;
      mergeMethod.invoke(result, parsed);
      return result;
    } catch (InvocationTargetException e) {
      var cause = e.getCause();
      throw new IllegalArgumentException("无法解析 NBT: " + cause.getMessage(), cause);
    } catch (ReflectiveOperationException | IllegalArgumentException e) {
      throw new IllegalArgumentException("无法应用 NBT: " + e.getMessage(), e);
    }
  }

  /** Resolve older saved Bukkit world identifiers before handing the player to Folia. */
  public static @Nullable World savedWorld(
      @Nullable UUID worldId, String worldName, String dimension, World defaultWorld) {
    if (worldId != null) {
      return Bukkit.getWorld(worldId);
    }
    if (!worldName.isEmpty()) {
      return Bukkit.getWorld(worldName);
    }
    if (!dimension.isEmpty()) {
      var key = NamespacedKey.fromString(dimension);
      if (key != null) {
        return Bukkit.getWorld(key);
      }
      return null;
    }
    return defaultWorld;
  }

  private static @NotNull Object parseCached(@NotNull String snbt)
      throws ReflectiveOperationException {
    synchronized (parsedCache) {
      var cached = parsedCache.get(snbt);
      if (cached != null) {
        return cached;
      }
    }

    init();
    var parsed = parseMethod.invoke(null, snbt);
    synchronized (parsedCache) {
      parsedCache.put(snbt, parsed);
    }
    return parsed;
  }

  private static void init() throws ReflectiveOperationException {
    if (parseMethod != null) {
      return;
    }
    synchronized (NbtApply.class) {
      if (parseMethod != null) {
        return;
      }

      var loader = NbtApply.class.getClassLoader();
      var parser = Class.forName(TAG_PARSER, true, loader);
      Method parserMethod = null;
      for (var name : PARSE_METHODS) {
        try {
          parserMethod = parser.getMethod(name, String.class);
          break;
        } catch (NoSuchMethodException ignored) {
          // 版本间方法名不同, 逐个尝试
        }
      }
      if (parserMethod == null) {
        throw new NoSuchMethodException("net.minecraft.nbt.TagParser 没有可用的 SNBT 解析方法");
      }

      var tagClass = Class.forName(COMPOUND_TAG, true, loader);
      var constructor = tagClass.getConstructor();
      var merge = tagClass.getMethod("merge", tagClass);
      compoundClass = tagClass;
      compoundConstructor = constructor;
      mergeMethod = merge;
      parseMethod = parserMethod;
    }
  }
}
