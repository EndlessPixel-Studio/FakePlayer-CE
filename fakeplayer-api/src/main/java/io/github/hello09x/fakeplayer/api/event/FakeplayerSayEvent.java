package io.github.hello09x.fakeplayer.api.event;

import java.util.Objects;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** 假人即将发言。取消后本次发言不会广播。 */
public final class FakeplayerSayEvent extends FakeplayerEvent implements Cancellable {

  private static final HandlerList HANDLERS = new HandlerList();

  private final String message;

  private boolean cancelled;

  public FakeplayerSayEvent(@NotNull Player player, @NotNull String message) {
    super(player);
    this.message = Objects.requireNonNull(message, "message");
  }

  /**
   * @return 本次发言内容
   */
  @NotNull
  public String getMessage() {
    return this.message;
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
