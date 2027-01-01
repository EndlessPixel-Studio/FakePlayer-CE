package io.github.endlesspixel.fakeplayer.core.http;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.devtools.core.utils.ComponentUtils;
import io.github.hello09x.fakeplayer.api.event.FakeplayerQuitEvent;
import io.github.hello09x.fakeplayer.api.event.FakeplayerSayEvent;
import io.github.hello09x.fakeplayer.api.event.FakeplayerSpawnedEvent;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.NotNull;

/** 把假人生成 / 发言 / 移除事件转发到 HTTP SSE 事件中心。 */
@Singleton
public class HttpEventBridgeListener implements Listener {

  private final HttpEventManager events;
  private final FakeplayerManager manager;

  @Inject
  public HttpEventBridgeListener(HttpEventManager events, FakeplayerManager manager) {
    this.events = events;
    this.manager = manager;
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onSpawned(@NotNull FakeplayerSpawnedEvent event) {
    var player = event.getPlayer();
    events.publishSpawn(player, manager.getCreatorName(player));
  }

  @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
  public void onSay(@NotNull FakeplayerSayEvent event) {
    events.publishChat(event.getPlayer(), event.getMessage());
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(@NotNull FakeplayerQuitEvent event) {
    var reason = event.getReason() == null ? null : ComponentUtils.toString(event.getReason());
    events.publishRemove(event.getPlayer(), manager.getCreatorName(event.getPlayer()), reason);
  }
}
