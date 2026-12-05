package io.github.hello09x.fakeplayer.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.EquipmentSlot;

/** 玩家右键与假人交互（查看背包 / 末影箱）。 */
public final class FakeplayerInteractedEvent extends FakeplayerEvent {

  private static final HandlerList HANDLERS = new HandlerList();

  private final Player source;
  private final EquipmentSlot hand;

  public FakeplayerInteractedEvent(Player player, Player source, EquipmentSlot hand) {
    super(player);
    this.source = source;
    this.hand = hand;
  }

  /**
   * @return 发起交互的玩家
   */
  public Player getSource() {
    return this.source;
  }

  /**
   * @return 交互使用的手
   */
  public EquipmentSlot getHand() {
    return this.hand;
  }

  public static HandlerList getHandlerList() {
    return HANDLERS;
  }

  @Override
  public HandlerList getHandlers() {
    return HANDLERS;
  }
}
