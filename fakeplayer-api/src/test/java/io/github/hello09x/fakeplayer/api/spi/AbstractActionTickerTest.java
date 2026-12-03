package io.github.hello09x.fakeplayer.api.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 验证上提到 api 的调度逻辑与原先行为一致。 */
class AbstractActionTickerTest {

  @Test
  void getSettingReturnsSameInstance() {
    var setting = ActionSetting.interval(2);
    var ticker = new TestTicker(setting);

    assertSame(setting, ticker.getSetting());
  }

  @Test
  void stopSettingStopsImmediately() {
    var setting = ActionSetting.stop();
    var action = new RecordingAction();
    var ticker = new TestTicker(setting);
    ticker.action = action;

    assertTrue(ticker.tick());
    assertEquals(1, action.stopCalls);
  }

  @Test
  void waitCountsDownWithoutTickingAction() {
    var setting = new ActionSetting(-1, 3, 2);
    var action = new RecordingAction();
    var ticker = new TestTicker(setting);
    ticker.action = action;

    assertFalse(ticker.tick()); // wait 2 -> 1
    assertEquals(1, setting.wait);
    assertEquals(0, action.tickCalls);
    assertEquals(1, action.inactiveCalls);

    assertFalse(ticker.tick()); // wait 1 -> 0
    assertEquals(0, action.tickCalls);
    assertEquals(2, action.inactiveCalls);

    assertFalse(ticker.tick()); // 开始执行, action 返回 false
    assertEquals(1, action.tickCalls);
    assertEquals(3, setting.wait); // 冷却重置为 interval
  }

  @Test
  void remainsDecrementsOnlyWhenActionActs() {
    var setting = new ActionSetting(3, 0);
    var action = new RecordingAction();
    action.act = true;
    var ticker = new TestTicker(setting);
    ticker.action = action;

    assertFalse(ticker.tick());
    assertEquals(2, setting.remains);
    assertFalse(ticker.tick());
    assertEquals(1, setting.remains);
    assertFalse(ticker.tick());
    assertEquals(0, setting.remains);
    assertTrue(ticker.tick()); // remains == 0 -> 完成
  }

  @Test
  void inactiveTickAndStopDelegateToAction() {
    var ticker = new TestTicker(ActionSetting.continuous());
    var action = new RecordingAction();
    ticker.action = action;

    ticker.inactiveTick();
    ticker.stop();

    assertEquals(1, action.inactiveCalls);
    assertEquals(1, action.stopCalls);
  }

  /** 最小的测试子类, 只提供调度器基类所需的桥接引用。 */
  private static final class TestTicker extends AbstractActionTicker {

    TestTicker(ActionSetting setting) {
      super(null, setting);
    }
  }

  private static final class RecordingAction implements Action {

    boolean act;
    int tickCalls;
    int inactiveCalls;
    int stopCalls;

    @Override
    public boolean tick() {
      tickCalls++;
      return act;
    }

    @Override
    public void inactiveTick() {
      inactiveCalls++;
    }

    @Override
    public void stop() {
      stopCalls++;
    }
  }
}
