package io.github.hello09x.fakeplayer.api.event;

import java.util.Objects;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

/** 假人生命周期事件的公共基类。 */
public abstract class FakeplayerEvent extends Event {

  private final Player player;

  protected FakeplayerEvent(Player player) {
    this.player = Objects.requireNonNull(player, "player");
  }

  /**
   * @return 事件涉及的假人（Bukkit 玩家实体）
   */
  public Player getPlayer() {
    return this.player;
  }
}
