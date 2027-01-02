package io.github.hello09x.fakeplayer.core.compat.login;

import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.jetbrains.annotations.NotNull;

/** AuthMe 6 重写时丢失的同名重复登录保护: 同名真人加入时踢掉旧的真人会话, 假人永不踢。 */
public final class AuthMeGhostListener implements Listener {

  private final FakeplayerManager manager;

  public AuthMeGhostListener(@NotNull FakeplayerManager manager) {
    this.manager = manager;
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(@NotNull PlayerJoinEvent event) {
    var joined = event.getPlayer();
    if (manager.isFake(joined)) {
      return;
    }
    var name = joined.getName().toLowerCase(Locale.ROOT);
    for (var online : Bukkit.getOnlinePlayers()) {
      if (online == joined || !online.getName().toLowerCase(Locale.ROOT).equals(name)) {
        continue;
      }
      if (manager.isFake(online)) {
        continue;
      }
      // 踢出必须在实体自己的线程执行 (Folia)
      Schedulers.entity(
          Main.getInstance(),
          online,
          () -> {
            var format =
                Main.getInjector()
                    .getInstance(PluginTranslator.class)
                    .translate("fakeplayer.compat.authme.ghost-kick", LangUtils.getLocale(online));
            online.kickPlayer(format == null ? "" : format.format(new Object[0]));
          });
    }
  }
}
