package io.github.hello09x.fakeplayer.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** 假人已完成退出与资源清理。 */
public final class FakeplayerQuitedEvent extends FakeplayerEvent {

  private static final HandlerList HANDLERS = new HandlerList();

  public FakeplayerQuitedEvent(Player player) {
    super(player);
  }

  public static HandlerList getHandlerList() {
    return HANDLERS;
  }

  @Override
  public HandlerList getHandlers() {
    return HANDLERS;
  }
}
