package io.github.hello09x.fakeplayer.api.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ActionSettingAndTickerTest {

  @Test
  void isStopMatchesEqualsStopSemanticsAcrossSettingsAndMutations() {
    ActionSetting[] samples = {
      ActionSetting.stop(),
      new ActionSetting(0, 0, 0, "msg"),
      new ActionSetting(0, 1),
      new ActionSetting(1, 0),
      ActionSetting.once(),
      ActionSetting.interval(1),
      ActionSetting.continuous(),
      new ActionSetting(0, 0, 2)
    };
    for (var setting : samples) {
      assertEquals(setting.equals(ActionSetting.stop()), setting.isStop());
      setting.wait++;
      assertEquals(setting.equals(ActionSetting.stop()), setting.isStop());
    }
  }

  @Test
  void tickerWithNullActionCompletesImmediatelyWithoutThrowing() {
    var ticker = new AbstractActionTicker(null, ActionSetting.continuous()) {};

    assertTrue(ticker.tick());
    ticker.inactiveTick();
    ticker.stop();
  }

  @Test
  void tickerWithActionKeepsNormalScheduling() {
    var setting = new ActionSetting(1, 0);
    var ticker = new AbstractActionTicker(null, setting) {};
    var action = new CountingAction();
    ticker.action = action;

    assertFalse(ticker.tick());
    assertEquals(1, action.ticks);
    assertEquals(0, setting.remains);
    assertTrue(ticker.tick());
    assertEquals(1, action.inactiveCalls);
  }

  private static final class CountingAction implements Action {
    int ticks;
    int inactiveCalls;

    @Override
    public boolean tick() {
      ticks++;
      return true;
    }

    @Override
    public void inactiveTick() {
      inactiveCalls++;
    }

    @Override
    public void stop() {}
  }
}
