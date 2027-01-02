package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class CronExpressionTest {

  private static ZonedDateTime time(int year, int month, int day, int hour, int minute) {
    return ZonedDateTime.of(year, month, day, hour, minute, 0, 0, ZoneId.of("UTC"));
  }

  @Test
  void matchesDailyCron() {
    var cron = CronExpression.parse("0 20 * * *");
    assertTrue(cron.matches(time(2027, 1, 2, 20, 0)));
    assertFalse(cron.matches(time(2027, 1, 2, 20, 1)));
    assertFalse(cron.matches(time(2027, 1, 2, 19, 0)));
    assertEquals(time(2027, 1, 2, 20, 0), cron.nextAfter(time(2027, 1, 2, 10, 30)));
    assertEquals(time(2027, 1, 3, 20, 0), cron.nextAfter(time(2027, 1, 2, 20, 0)));
  }

  @Test
  void supportsStepsRangesListsAndSundaySeven() {
    var cron = CronExpression.parse("*/15 9-17 * * 1-5");
    assertTrue(cron.matches(time(2027, 1, 4, 9, 45))); // Monday
    assertFalse(cron.matches(time(2027, 1, 4, 9, 46)));
    assertFalse(cron.matches(time(2027, 1, 2, 9, 0))); // Saturday

    var sunday = CronExpression.parse("0 8 * * 7");
    assertTrue(sunday.matches(time(2027, 1, 3, 8, 0)));
    assertFalse(sunday.matches(time(2027, 1, 4, 8, 0)));

    var list = CronExpression.parse("5,10/20 * * * *");
    assertTrue(list.matches(time(2027, 1, 2, 0, 5)));
    assertTrue(list.matches(time(2027, 1, 2, 0, 10)));
    assertTrue(list.matches(time(2027, 1, 2, 0, 30)));
  }

  @Test
  void bothDayFieldsRestrictedUsesStandardOrSemantics() {
    var cron = CronExpression.parse("0 0 1 * 1"); // 1st of month OR Monday
    assertTrue(cron.matches(time(2027, 2, 1, 0, 0))); // Monday + 1st
    assertTrue(cron.matches(time(2027, 3, 1, 0, 0))); // 1st not Monday
    assertTrue(cron.matches(time(2027, 2, 8, 0, 0))); // Monday not 1st
    assertFalse(cron.matches(time(2027, 2, 9, 0, 0)));
  }

  @Test
  void rejectsMalformedExpressions() {
    assertThrows(IllegalArgumentException.class, () -> CronExpression.parse("* * * *"));
    assertThrows(IllegalArgumentException.class, () -> CronExpression.parse("60 * * * *"));
    assertThrows(IllegalArgumentException.class, () -> CronExpression.parse("* * * * */0"));
    assertThrows(IllegalArgumentException.class, () -> CronExpression.parse("5-1 * * * *"));
  }

  @Test
  void impossibleDateReturnsNull() {
    var cron = CronExpression.parse("0 0 31 2 *");
    assertNull(cron.nextAfter(time(2027, 1, 1, 0, 0)));
  }

  @Test
  void leapDayCronFindsNextOccurrence() {
    var cron = CronExpression.parse("0 12 29 2 *");
    var next = cron.nextAfter(time(2027, 1, 1, 0, 0));
    assertNotNull(next);
    assertEquals(2028, next.getYear());
    assertEquals(2, next.getMonthValue());
    assertEquals(29, next.getDayOfMonth());
  }
}
