package io.github.hello09x.fakeplayer.api.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 第三方动作通过 SimpleActionTicker 复用与内置动作一致的调度循环。 */
class SimpleActionTickerTest {

  @Test
  void delegatesToWrappedAction() {
    var setting = ActionSetting.once();
    var action = new RecordingAction();
    var ticker = new SimpleActionTicker(null, action, setting);

    assertFalse(ticker.tick());
    assertEquals(1, action.ticks);
    assertEquals(0, setting.remains);

    ticker.stop();
    assertEquals(1, action.stops);
  }

  @Test
  void stopSettingStopsImmediately() {
    var action = new RecordingAction();
    var ticker = new SimpleActionTicker(null, action, ActionSetting.stop());

    assertTrue(ticker.tick());
    assertEquals(1, action.stops);
    assertEquals(0, action.ticks);
  }

  private static final class RecordingAction implements Action {

    private int ticks;
    private int stops;

    @Override
    public boolean tick() {
      ticks++;
      return true;
    }

    @Override
    public void inactiveTick() {}

    @Override
    public void stop() {
      stops++;
    }
  }
}
