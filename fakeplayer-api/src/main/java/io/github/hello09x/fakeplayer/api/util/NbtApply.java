package io.github.hello09x.fakeplayer.api.util;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 用 SNBT 覆盖玩家存档, 反射实现以免 api/core 依赖 NMS 类型。 */
public final class NbtApply {

  private static final String TAG_PARSER = "net.minecraft.nbt.TagParser";
  private static final String COMPOUND_TAG = "net.minecraft.nbt.CompoundTag";
  private static final String[] PARSE_METHODS = {"parseCompoundFully", "parseTag", "parse"};

  /** NMS 反射句柄, 首次使用时惰性初始化, 之后整个插件生命周期内复用 */
  private static volatile @Nullable Handle handle;

  private NbtApply() {}

  /**
   * 解析 SNBT 字符串并把结果合并到已有玩家档案中, 同名字段由 SNBT 覆盖。
   *
   * @param saved 已读出的玩家档案, 允许为 null
   * @param snbt 要应用的 SNBT, 为空时原样返回
   * @return 合并后的 CompoundTag (NMS 对象)
   */
  public static @Nullable Object merge(@Nullable Object saved, @Nullable String snbt) {
    if (snbt == null || snbt.isBlank()) {
      return saved;
    }
    return merge(saved, parse(snbt));
  }

  /**
   * 把已经解析好的 CompoundTag 合并到已有玩家档案中, 供运行链复用上层校验阶段的解析结果, 避免同一份 SNBT 被解析两次。
   *
   * @param saved 已读出的玩家档案, 允许为 null
   * @param tag 已解析的 CompoundTag (NMS 对象), 为兼容旧调用也接受原始 SNBT 字符串
   * @return 合并后的 CompoundTag (NMS 对象)
   */
  public static @Nullable Object merge(@Nullable Object saved, @Nullable Object tag) {
    if (tag instanceof String snbt) {
      return merge(saved, snbt);
    }
    if (tag == null) {
      return saved;
    }
    var h = getHandle();
    if (!h.compoundTag.isInstance(tag)) {
      throw new IllegalArgumentException("SNBT 必须是一个 compound");
    }
    var result = saved == null ? newCompound(h) : saved;
    try {
      h.mergeMethod.invoke(result, tag);
    } catch (InvocationTargetException e) {
      var cause = e.getCause();
      throw new IllegalArgumentException("无法应用 NBT: " + cause.getMessage(), cause);
    } catch (ReflectiveOperationException | IllegalArgumentException e) {
      throw new IllegalArgumentException("无法应用 NBT: " + e.getMessage(), e);
    }
    return result;
  }

  /**
   * 解析 SNBT 字符串并返回解析后的 CompoundTag, 供上层校验后复用。
   *
   * @param snbt 要解析的 SNBT
   * @return 解析后的 CompoundTag (NMS 对象)
   */
  public static @NotNull Object parse(@NotNull String snbt) {
    var h = getHandle();
    try {
      var parsed = h.parseMethod.invoke(null, snbt);
      if (!h.compoundTag.isInstance(parsed)) {
        throw new IllegalArgumentException("SNBT 必须是一个 compound");
      }
      return parsed;
    } catch (InvocationTargetException e) {
      var cause = e.getCause();
      throw new IllegalArgumentException("无法解析 NBT: " + cause.getMessage(), cause);
    } catch (ReflectiveOperationException | IllegalArgumentException e) {
      throw new IllegalArgumentException("无法解析 NBT: " + e.getMessage(), e);
    }
  }

  private static @NotNull Handle getHandle() {
    var current = handle;
    if (current != null) {
      return current;
    }
    synchronized (NbtApply.class) {
      current = handle;
      if (current == null) {
        current = initHandle();
        handle = current;
      }
      return current;
    }
  }

  private static @NotNull Handle initHandle() {
    var loader = NbtApply.class.getClassLoader();
    try {
      var compoundTag = Class.forName(COMPOUND_TAG, true, loader);
      var parser = Class.forName(TAG_PARSER, true, loader);
      return new Handle(
          compoundTag,
          parseMethod(parser),
          compoundTag.getMethod("merge", compoundTag),
          compoundTag.getConstructor());
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("无法初始化 NBT 反射: " + e.getMessage(), e);
    }
  }

  private static @NotNull Method parseMethod(@NotNull Class<?> parser)
      throws ReflectiveOperationException {
    for (var name : PARSE_METHODS) {
      try {
        return parser.getMethod(name, String.class);
      } catch (NoSuchMethodException ignored) {
        // 不同版本的解析方法名不同, 逐个尝试
      }
    }
    throw new NoSuchMethodException("net.minecraft.nbt.TagParser 没有可用的 SNBT 解析方法");
  }

  private static @NotNull Object newCompound(@NotNull Handle h) {
    try {
      return h.constructor.newInstance();
    } catch (InvocationTargetException e) {
      var cause = e.getCause();
      throw new IllegalArgumentException("无法创建 CompoundTag: " + cause.getMessage(), cause);
    } catch (ReflectiveOperationException | IllegalArgumentException e) {
      throw new IllegalArgumentException("无法创建 CompoundTag: " + e.getMessage(), e);
    }
  }

  /** 缓存的 NMS 反射句柄 */
  private record Handle(
      @NotNull Class<?> compoundTag,
      @NotNull Method parseMethod,
      @NotNull Method mergeMethod,
      @NotNull Constructor<?> constructor) {}
}
