package io.github.hello09x.fakeplayer.core.manager.action;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionTicker;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import java.lang.reflect.Field;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ActionManagerLifecycleTest {

  private Object previousMain;
  private FakeplayerConfig config;
  private NMSBridge bridge;
  private ActionRegistryImpl registry;
  private Player player;

  @BeforeEach
  void setUp() throws Exception {
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("ActionManagerLifecycleTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    previousMain = instance.get(null);
    instance.set(null, main);

    config = mock(FakeplayerConfig.class);
    bridge = mock(NMSBridge.class);
    registry = new ActionRegistryImpl();
    player = mock(Player.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    when(player.isValid()).thenReturn(true);
  }

  @AfterEach
  void tearDown() throws Exception {
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, previousMain);
  }

  private ActionManager newManager() {
    var manager = new ActionManager(bridge, registry, config);
    manager.budget = new ActionTickBudget(() -> 1);
    when(config.getActionPerTickLimit()).thenReturn(0);
    return manager;
  }

  private ActionTicker mockTicker(ActionSetting setting) {
    var ticker = mock(ActionTicker.class);
    when(ticker.getSetting()).thenReturn(setting);
    return ticker;
  }

  @Test
  void stopClearsTickersWithoutAllocatingReplacementActions() {
    var manager = newManager();
    var jump = mockTicker(ActionSetting.interval(1));
    var say = mockTicker(ActionSetting.interval(2));
    when(bridge.createAction(eq(player), eq(ActionType.JUMP), any(ActionSetting.class)))
        .thenReturn(jump);
    when(bridge.createAction(eq(player), eq(ActionType.SAY), any(ActionSetting.class)))
        .thenReturn(say);

    manager.setAction(player, ActionType.JUMP, ActionSetting.interval(1));
    manager.setAction(player, ActionType.SAY, ActionSetting.interval(2));

    manager.stop(player);

    verify(jump, times(1)).stop();
    verify(say, times(1)).stop();
    // 只为最初的两次 setAction 各创建一次 ticker, stop 不再新建 stop() 占位实例
    verify(bridge, times(2))
        .createAction(eq(player), any(ActionType.class), any(ActionSetting.class));

    assertFalse(manager.hasActiveAction(player, ActionType.JUMP));
    assertFalse(manager.hasActiveAction(player, ActionType.SAY));
    manager.tick(player);
    verify(jump, never()).tick();
    verify(say, never()).tick();
  }

  @Test
  void stopClearsCustomActionsWithoutRecreatingThem() {
    var manager = newManager();
    var customTicker = mockTicker(ActionSetting.interval(1));
    registry.register("my_custom", (fake, setting, nms) -> customTicker);

    manager.setAction(player, "my_custom", ActionSetting.interval(1));
    assertEquals(1, manager.getActiveActionNames(player).size());

    manager.stop(player);

    verify(customTicker, times(1)).stop();
    assertFalse(manager.hasActiveAction(player, "my_custom"));
    assertTrue(manager.getActiveActionNames(player).isEmpty());
    manager.tick(player);
    verify(customTicker, never()).tick();
  }

  @Test
  void invalidPlayerCleanupContinuesWhenOneStopThrows() {
    var manager = newManager();
    var badJump = mockTicker(ActionSetting.interval(1));
    var goodSay = mockTicker(ActionSetting.interval(1));
    var customTicker = mockTicker(ActionSetting.interval(1));
    when(bridge.createAction(eq(player), eq(ActionType.JUMP), any(ActionSetting.class)))
        .thenReturn(badJump);
    when(bridge.createAction(eq(player), eq(ActionType.SAY), any(ActionSetting.class)))
        .thenReturn(goodSay);
    registry.register("my_custom", (fake, setting, nms) -> customTicker);

    doThrow(new IllegalStateException("boom")).when(badJump).stop();

    manager.setAction(player, ActionType.JUMP, ActionSetting.interval(1));
    manager.setAction(player, ActionType.SAY, ActionSetting.interval(1));
    manager.setAction(player, "my_custom", ActionSetting.interval(1));

    when(player.isValid()).thenReturn(false);
    assertDoesNotThrow(() -> manager.tick(player));

    verify(badJump, times(1)).stop();
    verify(goodSay, times(1)).stop();
    verify(customTicker, times(1)).stop();
    assertEquals(0, manager.getActiveActionNames(player).size());
    assertFalse(manager.hasActiveAction(player, ActionType.JUMP));
    assertFalse(manager.hasActiveAction(player, "my_custom"));
  }

  @Test
  void throwingTickerIsRemovedInsteadOfRetriedAndLoggedEveryTick() {
    var manager = newManager();
    var failing = mockTicker(ActionSetting.interval(1));
    when(failing.tick()).thenThrow(new NullPointerException("broken action"));
    when(bridge.createAction(eq(player), eq(ActionType.JUMP), any(ActionSetting.class)))
        .thenReturn(failing);

    manager.setAction(player, ActionType.JUMP, ActionSetting.interval(1));

    assertDoesNotThrow(() -> manager.tick(player));
    assertFalse(manager.hasActiveAction(player, ActionType.JUMP));

    manager.tick(player);
    manager.tick(player);

    verify(failing, times(1)).tick();
    verify(failing, times(1)).stop();
  }
}
