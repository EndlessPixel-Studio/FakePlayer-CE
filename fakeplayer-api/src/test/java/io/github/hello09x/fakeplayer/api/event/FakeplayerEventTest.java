package io.github.hello09x.fakeplayer.api.event;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;

/** 验证事件的基本契约：持有玩家、HandlerList 正确、可取消事件状态正确。 */
class FakeplayerEventTest {

  @Test
  void preparingEventIsCancellable() {
    var player = player();
    var event = new FakeplayerPreparingEvent(player);

    assertSame(player, event.getPlayer());
    assertSame(FakeplayerPreparingEvent.getHandlerList(), event.getHandlers());
    assertFalse(event.isCancelled());
    event.setCancelled(true);
    assertTrue(event.isCancelled());
  }

  @Test
  void sayEventIsCancellable() {
    var player = player();
    var event = new FakeplayerSayEvent(player, "hello");

    assertSame(player, event.getPlayer());
    assertSame("hello", event.getMessage());
    assertSame(FakeplayerSayEvent.getHandlerList(), event.getHandlers());
    assertFalse(event.isCancelled());
    event.setCancelled(true);
    assertTrue(event.isCancelled());
  }

  @Test
  void lifecycleEventsExposeHandlerList() {
    var player = player();

    assertSame(
        FakeplayerConnectedEvent.getHandlerList(),
        new FakeplayerConnectedEvent(player).getHandlers());
    assertSame(
        FakeplayerSpawnedEvent.getHandlerList(), new FakeplayerSpawnedEvent(player).getHandlers());
    assertSame(
        FakeplayerQuitedEvent.getHandlerList(), new FakeplayerQuitedEvent(player).getHandlers());
  }

  @Test
  void quitEventKeepsReason() {
    var reason = Component.text("removed");
    var event = new FakeplayerQuitEvent(player(), reason);

    assertSame(reason, event.getReason());
    assertSame(FakeplayerQuitEvent.getHandlerList(), event.getHandlers());
  }

  @Test
  void interactEventKeepsSourceAndHand() {
    var fake = player();
    var source = player();
    var event = new FakeplayerInteractedEvent(fake, source, EquipmentSlot.HAND);

    assertSame(fake, event.getPlayer());
    assertSame(source, event.getSource());
    assertSame(EquipmentSlot.HAND, event.getHand());
    assertSame(FakeplayerInteractedEvent.getHandlerList(), event.getHandlers());
  }

  private static Player player() {
    return (Player)
        Proxy.newProxyInstance(
            FakeplayerEventTest.class.getClassLoader(),
            new Class<?>[] {Player.class},
            (proxy, method, args) -> null);
  }
}
