package io.github.hello09x.fakeplayer.core.compat.login;

import io.github.hello09x.fakeplayer.core.Main;
import java.lang.reflect.Method;
import java.security.SecureRandom;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

/**
 * AuthMe (AuthMeReloaded) 兼容实现。
 *
 * <p>AuthMe 5.x 暴露 {@code AuthMeApi}, 6.x 重写后改名为 {@code AuthmeApi} 且 {@code forceLogin} 对无数据库账号的玩家
 * 不再生效。这里通过目标插件自身的类加载器动态绑定两套 API, 为假人注册临时账号并自动登录, 退出时反注册; 同名账号若不是本插件创建的则跳过, 避免劫持真人账号。
 */
public class AuthMeCompat implements LoginCompat {

  private static final String PLUGIN_NAME = "AuthMe";
  private static final String[] API_CLASSES = {
    "fr.xephi.authme.api.v3.AuthMeApi", "fr.xephi.authme.api.v3.AuthmeApi"
  };

  private Class<?> apiClass;
  private Method getInstanceMethod;
  private Method isRegisteredMethod;
  private Method isAuthenticatedMethod;
  private Method forceLoginMethod;
  private Method forceRegisterAutoMethod;
  private Method forceRegisterMethod;
  private Method forceUnregisterNameMethod;
  private Method forceUnregisterPlayerMethod;
  private AuthMeBotAccountStore store;
  private boolean resolved;

  @Override
  public @NotNull String pluginName() {
    return PLUGIN_NAME;
  }

  @Override
  public void onEnable() {
    store();
    if (!bind()) {
      return;
    }
    // 上次崩溃或强关可能留下临时账号, 启动时按记录清理, 只动本插件创建过的名字
    var leftovers = store.snapshot();
    for (var name : leftovers) {
      forceUnregister(name);
    }
    store.clear();
    Main.getInstance()
        .getLogger()
        .info(
            "AuthMe API bound: "
                + apiClass.getName()
                + ", cleaned "
                + leftovers.size()
                + " stale bot accounts");
  }

  @Override
  public void exempt(@NotNull Player fakePlayer) {
    if (!bind()) {
      return;
    }
    var api = apiInstance();
    if (api == null) {
      // AuthMe 尚未完全初始化
      return;
    }
    var name = fakePlayer.getName();
    try {
      var registered = (boolean) isRegisteredMethod.invoke(api, name);
      if (registered) {
        if (!store().contains(name)) {
          Main.getInstance().getLogger().warning("跳过 AuthMe 账号 " + name + " 的假人登录: 该账号并非由本插件创建");
          return;
        }
        forceLoginMethod.invoke(api, fakePlayer);
        return;
      }
      store().add(name);
      forceRegister(fakePlayer, api);
      if (isAuthenticatedMethod != null
          && !(boolean) isAuthenticatedMethod.invoke(api, fakePlayer)) {
        forceLoginMethod.invoke(api, fakePlayer);
      }
      store().persistIfNeeded();
    } catch (Throwable t) {
      Main.getInstance()
          .getLogger()
          .warning("无法将假人 " + name + " 标记为已登录 (AuthMe): " + t.getMessage());
    }
  }

  @Override
  public void cleanup(@NotNull Player fakePlayer) {
    if (!store().remove(fakePlayer.getName())) {
      return;
    }
    if (bind()) {
      forceUnregister(fakePlayer.getName());
    }
    store().persistIfNeeded();
  }

  @Override
  public void cleanupAll() {
    var names = store().snapshot();
    if (bind()) {
      for (var name : names) {
        forceUnregister(name);
      }
    }
    store().clear();
  }

  private synchronized @NotNull AuthMeBotAccountStore store() {
    if (store == null) {
      store = new AuthMeBotAccountStore(Main.getInstance().getDataFolder().toPath());
    }
    return store;
  }

  private synchronized boolean bind() {
    if (resolved) {
      return apiClass != null;
    }
    resolved = true;
    Plugin plugin = Bukkit.getPluginManager().getPlugin(PLUGIN_NAME);
    if (plugin == null || !plugin.isEnabled()) {
      return false;
    }
    ClassLoader loader = plugin.getClass().getClassLoader();
    for (var candidate : API_CLASSES) {
      try {
        var clazz = loader.loadClass(candidate);
        var getInstance = findMethod(clazz, "getInstance");
        var isRegistered = findMethod(clazz, "isRegistered", String.class);
        var forceLogin = findMethod(clazz, "forceLogin", Player.class);
        if (getInstance == null || isRegistered == null || forceLogin == null) {
          continue;
        }
        apiClass = clazz;
        getInstanceMethod = getInstance;
        isRegisteredMethod = isRegistered;
        forceLoginMethod = forceLogin;
        isAuthenticatedMethod = findMethod(clazz, "isAuthenticated", Player.class);
        forceRegisterAutoMethod =
            findMethod(clazz, "forceRegister", Player.class, String.class, boolean.class);
        forceRegisterMethod = findMethod(clazz, "forceRegister", Player.class, String.class);
        forceUnregisterNameMethod = findMethod(clazz, "forceUnregister", String.class);
        forceUnregisterPlayerMethod = findMethod(clazz, "forceUnregister", Player.class);
        return true;
      } catch (ClassNotFoundException | LinkageError ignored) {
        // 尝试下一个 AuthMe API 类名
      }
    }
    return false;
  }

  private Object apiInstance() {
    try {
      return getInstanceMethod.invoke(null);
    } catch (Throwable t) {
      return null;
    }
  }

  public boolean isAuthenticated(@NotNull Player player) {
    if (!bind() || isAuthenticatedMethod == null) {
      return false;
    }
    try {
      return (boolean) isAuthenticatedMethod.invoke(apiInstance(), player);
    } catch (Throwable t) {
      return false;
    }
  }

  public boolean isRegistered(@NotNull String name) {
    if (!bind()) {
      return false;
    }
    try {
      return (boolean) isRegisteredMethod.invoke(apiInstance(), name);
    } catch (Throwable t) {
      return false;
    }
  }

  public void forceLoginIfPresent(@NotNull Player player) {
    if (!bind()) {
      return;
    }
    try {
      forceLoginMethod.invoke(apiInstance(), player);
    } catch (Throwable ignored) {
      // 由 AuthMe 自行处理超时
    }
  }

  private void forceRegister(@NotNull Player player, @NotNull Object api)
      throws ReflectiveOperationException {
    // AuthMe 默认 passwordMaxLength=30, 使用 16 位纯字母数字避免被注册流水线静默拒绝
    var password = randomPassword();
    if (forceRegisterAutoMethod != null) {
      forceRegisterAutoMethod.invoke(api, player, password, true);
    } else if (forceRegisterMethod != null) {
      forceRegisterMethod.invoke(api, player, password);
    } else {
      throw new NoSuchMethodException("forceRegister");
    }
  }

  private void forceUnregister(@NotNull String name) {
    if (forceUnregisterNameMethod == null || apiClass == null) {
      return;
    }
    try {
      forceUnregisterNameMethod.invoke(apiInstance(), name);
    } catch (Throwable t) {
      Main.getInstance().getLogger().warning("无法清理 AuthMe 临时账号 " + name + ": " + t.getMessage());
    }
  }

  private void forceUnregister(@NotNull Player player) {
    if (forceUnregisterPlayerMethod != null) {
      try {
        forceUnregisterPlayerMethod.invoke(apiInstance(), player);
        return;
      } catch (Throwable ignored) {
        // 回退按名字反注册
      }
    }
    forceUnregister(player.getName());
  }

  private static Method findMethod(Class<?> clazz, String name, Class<?>... params) {
    try {
      return clazz.getMethod(name, params);
    } catch (NoSuchMethodException e) {
      return null;
    }
  }

  private static String randomPassword() {
    final String chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    var rnd = new SecureRandom();
    var sb = new StringBuilder(16);
    for (int i = 0; i < 16; i++) {
      sb.append(chars.charAt(rnd.nextInt(chars.length())));
    }
    return sb.toString();
  }
}
