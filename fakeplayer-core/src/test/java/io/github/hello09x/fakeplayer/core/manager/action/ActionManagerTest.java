package io.github.hello09x.fakeplayer.core.manager.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.endlesspixel.fakeplayer.core.http.HttpEventManager;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionTicker;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import java.lang.reflect.Field;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ActionManagerTest {

  private FakeplayerConfig config;
  private NMSBridge bridge;
  private Player player;
  private final AtomicInteger tick = new AtomicInteger(1);

  @BeforeEach
  void setup() throws Exception {
    // ActionManager 的静态 log 依赖 Main.getInstance(), 测试期间塞入一个 mock
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("ActionManagerTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);

    config = mock(FakeplayerConfig.class);
    bridge = mock(NMSBridge.class);
    player = mock(Player.class);
    when(player.getUniqueId()).thenReturn(UUID.randomUUID());
    when(player.isValid()).thenReturn(true);
    tick.set(1);
  }

  private ActionManager newManager() {
    var manager = new ActionManager(bridge, new ActionRegistryImpl(), config);
    // 用可控的 tick 源替换 Bukkit::getCurrentTick
    manager.budget = new ActionTickBudget(tick::get);
    return manager;
  }

  private ActionTicker register(
      ActionManager manager, ActionType type, ActionSetting setting, boolean result) {
    var ticker = mock(ActionTicker.class);
    when(ticker.getSetting()).thenReturn(setting);
    when(ticker.tick()).thenReturn(result);
    when(bridge.createAction(eq(player), eq(type), any(ActionSetting.class))).thenReturn(ticker);
    manager.setAction(player, type, setting);
    return ticker;
  }

  private static int tickInvocations(ActionTicker ticker) {
    return (int)
        mockingDetails(ticker).getInvocations().stream()
            .filter(invocation -> "tick".equals(invocation.getMethod().getName()))
            .count();
  }

  @Test
  void actionsBeyondBudgetAreDeferredToNextTick() {
    var manager = newManager();
    when(config.getActionPerTickLimit()).thenReturn(1);
    var t1 = register(manager, ActionType.JUMP, ActionSetting.interval(1), false);
    var t2 = register(manager, ActionType.SAY, ActionSetting.interval(1), false);

    manager.tick(player);
    assertEquals(1, tickInvocations(t1) + tickInvocations(t2));

    tick.incrementAndGet();
    manager.tick(player);
    assertEquals(2, tickInvocations(t1) + tickInvocations(t2));
  }

  @Test
  void unlimitedWhenConfiguredZero() {
    var manager = newManager();
    when(config.getActionPerTickLimit()).thenReturn(0);
    var t1 = register(manager, ActionType.JUMP, ActionSetting.interval(1), false);
    var t2 = register(manager, ActionType.SAY, ActionSetting.interval(1), false);

    manager.tick(player);
    assertEquals(2, tickInvocations(t1) + tickInvocations(t2));
  }

  @Test
  void stopTickersRunEvenWhenBudgetIsExhausted() {
    var manager = newManager();
    when(config.getActionPerTickLimit()).thenReturn(1);
    var normal = register(manager, ActionType.JUMP, ActionSetting.interval(1), false);
    var stop = register(manager, ActionType.SAY, ActionSetting.stop(), false);

    manager.tick(player);
    // 无论遍历顺序如何, stop 都不被预算拦下, 普通动作也总能拿到预算
    verify(stop, times(1)).tick();
    verify(normal, times(1)).tick();
  }

  @Test
  void finishedTickersAreRemoved() {
    var manager = newManager();
    when(config.getActionPerTickLimit()).thenReturn(10);
    register(manager, ActionType.JUMP, ActionSetting.once(), true);
    register(manager, ActionType.SAY, ActionSetting.interval(1), false);

    manager.tick(player);
    assertFalse(manager.hasActiveAction(player, ActionType.JUMP));
    assertTrue(manager.hasActiveAction(player, ActionType.SAY));
  }

  @Test
  void replacingActionStopsPreviousTicker() {
    var manager = newManager();
    var previous = mock(ActionTicker.class);
    var next = mock(ActionTicker.class);
    when(previous.getSetting()).thenReturn(ActionSetting.interval(1));
    when(next.getSetting()).thenReturn(ActionSetting.interval(1));
    when(bridge.createAction(eq(player), eq(ActionType.GOTO), any(ActionSetting.class)))
        .thenReturn(previous, next);

    manager.setAction(player, ActionType.GOTO, ActionSetting.interval(1));
    manager.setAction(player, ActionType.GOTO, ActionSetting.interval(1));

    verify(previous, times(1)).stop();
  }

  @Test
  void stoppingActionCleansPreviousTicker() {
    var manager = newManager();
    var previous = mock(ActionTicker.class);
    var stopping = mock(ActionTicker.class);
    when(previous.getSetting()).thenReturn(ActionSetting.interval(1));
    when(stopping.getSetting()).thenReturn(ActionSetting.stop());
    when(bridge.createAction(eq(player), eq(ActionType.JUMP), any(ActionSetting.class)))
        .thenReturn(previous, stopping);

    manager.setAction(player, ActionType.JUMP, ActionSetting.interval(1));
    manager.stop(player);

    verify(previous, times(1)).stop();
  }

  @Test
  void actionLifecyclePublishesEvents() {
    var events = mock(HttpEventManager.class);
    var manager = new ActionManager(bridge, new ActionRegistryImpl(), config, events);
    manager.budget = new ActionTickBudget(tick::get);
    when(config.getActionPerTickLimit()).thenReturn(10);

    var once = mock(ActionTicker.class);
    when(once.getSetting()).thenReturn(ActionSetting.once());
    when(once.tick()).thenReturn(true);
    when(bridge.createAction(eq(player), eq(ActionType.JUMP), any(ActionSetting.class)))
        .thenReturn(once);
    manager.setAction(player, ActionType.JUMP, ActionSetting.once());
    verify(events).publishAction(player, "JUMP", "started");
    manager.tick(player);
    verify(events).publishAction(player, "JUMP", "finished");

    var recurring = mock(ActionTicker.class);
    when(recurring.getSetting()).thenReturn(ActionSetting.interval(1));
    when(bridge.createAction(eq(player), eq(ActionType.SAY), any(ActionSetting.class)))
        .thenReturn(recurring);
    manager.setAction(player, ActionType.SAY, ActionSetting.interval(1));
    verify(events).publishAction(player, "SAY", "started");
    manager.stop(player);
    verify(events).publishAction(player, "SAY", "stopped");
  }

  @Test
  void invalidPlayerTickersAreStoppedAndRemoved() {
    var manager = newManager();
    var ticker = register(manager, ActionType.JUMP, ActionSetting.interval(1), false);
    when(player.isValid()).thenReturn(false);

    manager.tick(player);
    verify(ticker).stop();
    assertFalse(manager.hasActiveAction(player, ActionType.JUMP));
  }
}
