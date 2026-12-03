package io.github.hello09x.fakeplayer.api.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 跨平台反射适配工具。
 *
 * <p>不同 Minecraft / 服务端版本之间, Bukkit 对象与 NMS 对象的转换方式、部分字段与方法的名称并不一致。 本类把这些差异集中在反射层处理,
 * 使各版本模块无需直接依赖彼此, 也无需重复实现这些适配逻辑。
 *
 * <p>本类只依赖 JDK 反射, 不引用任何 NMS 类型, 因此放在 api 模块供所有版本与 core 共用。
 */
public class Reflections {

  public static @Nullable Field getFirstFieldByType(
      @NotNull Class<?> clazz, @NotNull Class<?> fieldType, boolean includeStatic) {
    for (var field : clazz.getDeclaredFields()) {
      if (includeStatic ^ Modifier.isStatic(field.getModifiers())) {
        continue;
      }
      if (field.getType() == fieldType) {
        field.setAccessible(true);
        return field;
      }
    }
    return null;
  }

  public static @Nullable Field getFistFieldByTypeIncludeParent(
      @NotNull Class<?> clazz, @NotNull Class<?> fieldType) {
    for (var field : clazz.getDeclaredFields()) {
      if (field.getType() == fieldType) {
        field.setAccessible(true);
        return field;
      }
    }
    var superclass = clazz.getSuperclass();
    if (superclass == null || superclass == Object.class) {
      return null;
    }
    return getFistFieldByTypeIncludeParent(superclass, fieldType);
  }

  public static @Nullable Field getFirstFieldByAssignFromType(
      @NotNull Class<?> clazz, @NotNull Class<?> fieldType, boolean includeStatic) {
    for (var field : clazz.getDeclaredFields()) {
      if (includeStatic ^ Modifier.isStatic(field.getModifiers())) {
        continue;
      }
      if (fieldType.isAssignableFrom(field.getType())) {
        field.setAccessible(true);
        return field;
      }
    }
    return null;
  }

  public static Object getHandle(Object obj) {
    try {
      Method method = obj.getClass().getMethod("getHandle");
      method.setAccessible(true);
      return method.invoke(obj);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * 反射调用无参方法, 方法不存在或不可访问时静默失败
   *
   * @return 是否调用成功
   */
  public static boolean invokeVoid(@NotNull Object target, @NotNull String methodName) {
    try {
      var method = target.getClass().getDeclaredMethod(methodName);
      method.setAccessible(true);
      method.invoke(target);
      return true;
    } catch (ReflectiveOperationException | RuntimeException e) {
      return false;
    }
  }

  public static Object getServer(Object obj) {
    try {
      Method method = obj.getClass().getMethod("getServer");
      method.setAccessible(true);
      return method.invoke(obj);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }

  /**
   * Resolves the NMS {@code MinecraftServer} from a Bukkit {@link org.bukkit.Server}.
   *
   * <p>Some server forks (e.g. Leaf 1.21.11) changed the semantics of {@code
   * CraftServer#getServer()} so it no longer returns the {@code MinecraftServer} instance (it may
   * return the player list instead). To stay compatible, we first look for a field whose exact type
   * is the given {@code minecraftServerClass} (typically the {@code console} field on CraftServer),
   * and only fall back to the {@code getServer()} method when no such field exists.
   *
   * @param server the Bukkit server instance
   * @param minecraftServerClass the NMS {@code MinecraftServer} class of the current version
   * @return the NMS {@code MinecraftServer} instance
   */
  public static Object getMinecraftServer(Object server, Class<?> minecraftServerClass) {
    Field field = getFistFieldByTypeIncludeParent(server.getClass(), minecraftServerClass);
    if (field != null) {
      try {
        return field.get(server);
      } catch (Exception ignored) {
        // fall through to method-based lookup
      }
    }
    return getServer(server);
  }
}
