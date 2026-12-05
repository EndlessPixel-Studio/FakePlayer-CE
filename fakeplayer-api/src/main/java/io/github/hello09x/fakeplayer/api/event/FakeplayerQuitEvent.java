package io.github.hello09x.fakeplayer.api.event;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.Nullable;

/** 假人开始退出（与 Bukkit 的 {@code PlayerQuitEvent} 同一阶段）。 */
public final class FakeplayerQuitEvent extends FakeplayerEvent {

  private static final HandlerList HANDLERS = new HandlerList();

  private final @Nullable Component reason;

  public FakeplayerQuitEvent(Player player, @Nullable Component reason) {
    super(player);
    this.reason = reason;
  }

  /**
   * @return Bukkit 退出事件携带的退出消息，可能为 {@code null}
   */
  public @Nullable Component getReason() {
    return this.reason;
  }

  public static HandlerList getHandlerList() {
    return HANDLERS;
  }

  @Override
  public HandlerList getHandlers() {
    return HANDLERS;
  }
}
