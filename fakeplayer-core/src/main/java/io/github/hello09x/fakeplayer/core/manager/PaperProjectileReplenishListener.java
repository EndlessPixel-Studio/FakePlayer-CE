package io.github.hello09x.fakeplayer.core.manager;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.NotNull;

/** Paper 的投掷物填装监听: 使用 PaperAPI 的 {@link PlayerLaunchProjectileEvent}, 能精确拿到发射物品与手别。 */
@Singleton
public final class PaperProjectileReplenishListener implements Listener {

  private final FakeplayerReplenishManager delegate;

  @Inject
  public PaperProjectileReplenishListener(FakeplayerReplenishManager delegate) {
    this.delegate = delegate;
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void onProjectileLaunch(@NotNull PlayerLaunchProjectileEvent event) {
    this.delegate.onProjectileLaunch(event.getPlayer(), event.getItemStack());
  }
}
