package io.github.hello09x.fakeplayer.core.packet;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** 新玩家进服后重放 packet 假人的 Tab 条目。 */
@Singleton
public class PacketOnlyListener implements Listener {

  private final PacketFakeplayerManager manager;

  @Inject
  public PacketOnlyListener(PacketFakeplayerManager manager) {
    this.manager = manager;
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onJoin(PlayerJoinEvent event) {
    manager.resync(event.getPlayer());
  }
}
