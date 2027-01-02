package io.github.hello09x.fakeplayer.core.compat.login;

import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.lang.reflect.Method;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.jetbrains.annotations.NotNull;

/** AuthMe 6 丢失的 Floodgate 基岩玩家自动登录, 仅在配置开启且安装 Floodgate 时注册。 */
public final class AuthMeFloodgateListener implements Listener {

  private static final String FLOODGATE_PLUGIN = "floodgate";
  private static final String FLOODGATE_API = "org.geysermc.floodgate.api.FloodgateApi";

  private final AuthMeCompat authMe;
  private Object api;
  private Method isFloodgatePlayer;
  private boolean resolved;

  public AuthMeFloodgateListener(@NotNull AuthMeCompat authMe) {
    this.authMe = authMe;
  }

  @EventHandler(priority = EventPriority.LOW)
  public void onJoin(@NotNull PlayerJoinEvent event) {
    if (!bind()) {
      return;
    }
    var player = event.getPlayer();
    if (authMe.isAuthenticated(player)) {
      return;
    }
    Schedulers.entityLater(
        Main.getInstance(),
        player,
        1L,
        () -> {
          if (player.isOnline()
              && !authMe.isAuthenticated(player)
              && isBedrock(player.getUniqueId())) {
            authMe.forceLoginIfPresent(player);
          }
        });
  }

  private boolean isBedrock(UUID uuid) {
    try {
      return (boolean) isFloodgatePlayer.invoke(api, uuid);
    } catch (Throwable t) {
      return false;
    }
  }

  private synchronized boolean bind() {
    if (resolved) {
      return api != null;
    }
    resolved = true;
    var plugin = Bukkit.getPluginManager().getPlugin(FLOODGATE_PLUGIN);
    if (plugin == null || !plugin.isEnabled()) {
      return false;
    }
    try {
      var clazz = plugin.getClass().getClassLoader().loadClass(FLOODGATE_API);
      isFloodgatePlayer = clazz.getMethod("isFloodgatePlayer", UUID.class);
      api = clazz.getMethod("getInstance").invoke(null);
      return api != null;
    } catch (Throwable ignored) {
      return false;
    }
  }
}
