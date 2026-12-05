package io.github.hello09x.fakeplayer.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** 假人已建立网络连接并进入服务器玩家列表，但尚未完成进入世界的收尾工作。 */
public final class FakeplayerConnectedEvent extends FakeplayerEvent {

  private static final HandlerList HANDLERS = new HandlerList();

  public FakeplayerConnectedEvent(Player player) {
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
