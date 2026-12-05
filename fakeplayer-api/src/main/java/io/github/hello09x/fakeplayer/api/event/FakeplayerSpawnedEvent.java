package io.github.hello09x.fakeplayer.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** 假人已完成生成、进入世界并开始执行动作。 */
public final class FakeplayerSpawnedEvent extends FakeplayerEvent {

  private static final HandlerList HANDLERS = new HandlerList();

  public FakeplayerSpawnedEvent(Player player) {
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
