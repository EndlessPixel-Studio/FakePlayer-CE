package io.github.hello09x.fakeplayer.core.compat.luckperms;

import java.util.UUID;
import org.bukkit.Bukkit;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 通过反射读取 LuckPerms 分组信息，避免引入编译期硬依赖。 */
public final class LuckPermsHook {

  private final Object api;

  public LuckPermsHook() {
    this.api = load();
  }

  public boolean isAvailable() {
    return api != null;
  }

  public @Nullable String primaryGroup(@NotNull UUID uuid) {
    var userManager = invoke(api, "getUserManager");
    if (userManager == null) {
      return null;
    }
    var user = invoke(userManager, "getUser", UUID.class, uuid);
    return user == null ? null : string(invoke(user, "getPrimaryGroup"));
  }

  public @Nullable String prefix(@NotNull String group) {
    var data = groupData(group);
    return data == null ? null : string(invoke(data, "getPrefix"));
  }

  public @Nullable String suffix(@NotNull String group) {
    var data = groupData(group);
    return data == null ? null : string(invoke(data, "getSuffix"));
  }

  /** LuckPerms 权重越高，返回越小的值，TAB 中越靠前。 */
  public int order(@NotNull String group) {
    var groupManager = invoke(api, "getGroupManager");
    if (groupManager == null) {
      return 999;
    }
    var lpGroup = invoke(groupManager, "getGroup", String.class, group);
    if (lpGroup == null) {
      return 999;
    }
    var optional = invoke(lpGroup, "getWeight");
    if (optional == null) {
      return 999;
    }
    try {
      var present = (Boolean) optional.getClass().getMethod("isPresent").invoke(optional);
      if (present == null || !present) {
        return 999;
      }
      var weight = (Integer) optional.getClass().getMethod("getAsInt").invoke(optional);
      return weight == null ? 999 : Math.max(0, Math.min(999, 1000 - weight));
    } catch (ReflectiveOperationException | RuntimeException e) {
      return 999;
    }
  }

  private @Nullable Object groupData(@NotNull String group) {
    var groupManager = invoke(api, "getGroupManager");
    if (groupManager == null) {
      return null;
    }
    var lpGroup = invoke(groupManager, "getGroup", String.class, group);
    if (lpGroup == null) {
      return null;
    }
    var cached = invoke(lpGroup, "getCachedData");
    return cached == null ? null : invoke(cached, "getMetaData");
  }

  private static @Nullable Object load() {
    if (!Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
      return null;
    }
    try {
      return Class.forName("net.luckperms.api.LuckPermsProvider")
          .getMethod("get")
          .invoke(null);
    } catch (ReflectiveOperationException | LinkageError e) {
      return null;
    }
  }

  private static @Nullable Object invoke(@Nullable Object target, @NotNull String name) {
    if (target == null) {
      return null;
    }
    try {
      return target.getClass().getMethod(name).invoke(target);
    } catch (ReflectiveOperationException | RuntimeException e) {
      return null;
    }
  }

  private static @Nullable Object invoke(
      @Nullable Object target,
      @NotNull String name,
      @NotNull Class<?> parameterType,
      @NotNull Object argument) {
    if (target == null) {
      return null;
    }
    try {
      return target.getClass().getMethod(name, parameterType).invoke(target, argument);
    } catch (ReflectiveOperationException | RuntimeException e) {
      return null;
    }
  }

  private static @Nullable String string(@Nullable Object value) {
    if (value == null) {
      return null;
    }
    var text = value.toString();
    return text.isBlank() ? null : text;
  }
}
