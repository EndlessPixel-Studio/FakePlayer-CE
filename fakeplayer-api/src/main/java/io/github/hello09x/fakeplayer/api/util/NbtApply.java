package io.github.hello09x.fakeplayer.api.util;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 用 SNBT 覆盖玩家存档, 反射实现以免 api/core 依赖 NMS 类型。 */
public final class NbtApply {

  private static final String TAG_PARSER = "net.minecraft.nbt.TagParser";
  private static final String COMPOUND_TAG = "net.minecraft.nbt.CompoundTag";
  private static final String[] PARSE_METHODS = {
    "parseCompoundFully", "parseTag", "parse"
  };

  private NbtApply() {}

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
      var loader = NbtApply.class.getClassLoader();
      var parser = Class.forName(TAG_PARSER, true, loader);
      var compound = Class.forName(COMPOUND_TAG, true, loader);

      Object parsed = parse(parser, snbt);
      if (!compound.isInstance(parsed)) {
        throw new IllegalArgumentException("SNBT 必须是一个 compound");
      }

      var result = saved == null ? compound.getConstructor().newInstance() : saved;
      compound.getMethod("merge", compound).invoke(result, parsed);
      return result;
    } catch (InvocationTargetException e) {
      var cause = e.getCause();
      throw new IllegalArgumentException("无法解析 NBT: " + cause.getMessage(), cause);
    } catch (ReflectiveOperationException | IllegalArgumentException e) {
      throw new IllegalArgumentException("无法应用 NBT: " + e.getMessage(), e);
    }
  }

  private static @NotNull Object parse(@NotNull Class<?> parser, @NotNull String snbt)
      throws ReflectiveOperationException {
    for (var name : PARSE_METHODS) {
      Method method;
      try {
        method = parser.getMethod(name, String.class);
      } catch (NoSuchMethodException ignored) {
        continue;
      }
      return method.invoke(null, snbt);
    }
    throw new NoSuchMethodException("net.minecraft.nbt.TagParser 没有可用的 SNBT 解析方法");
  }
}
