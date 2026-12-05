package io.github.hello09x.fakeplayer.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;

/** 假人对象已构造、但尚未建立网络连接。取消后本次生成会被放弃。 */
public final class FakeplayerPreparingEvent extends FakeplayerEvent implements Cancellable {

  private static final HandlerList HANDLERS = new HandlerList();

  private boolean cancelled;

  public FakeplayerPreparingEvent(Player player) {
    super(player);
  }

  public static HandlerList getHandlerList() {
    return HANDLERS;
  }

  @Override
  public HandlerList getHandlers() {
    return HANDLERS;
  }

  @Override
  public boolean isCancelled() {
    return this.cancelled;
  }

  @Override
  public void setCancelled(boolean cancel) {
    this.cancelled = cancel;
  }
}
