package io.github.hello09x.fakeplayer.core.script;

import java.time.ZonedDateTime;
import java.util.BitSet;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Minimal 5-field cron expression parser/evaluator (minute hour day-of-month month day-of-week).
 */
public final class CronExpression {

  private static final int MAX_SEARCH_MINUTES = 366 * 4 * 24 * 60;

  private final BitSet minutes;
  private final BitSet hours;
  private final BitSet daysOfMonth;
  private final BitSet months;
  private final BitSet daysOfWeek;
  private final boolean domWildcard;
  private final boolean dowWildcard;

  private CronExpression(
      BitSet minutes,
      BitSet hours,
      BitSet daysOfMonth,
      BitSet months,
      BitSet daysOfWeek,
      boolean domWildcard,
      boolean dowWildcard) {
    this.minutes = minutes;
    this.hours = hours;
    this.daysOfMonth = daysOfMonth;
    this.months = months;
    this.daysOfWeek = daysOfWeek;
    this.domWildcard = domWildcard;
    this.dowWildcard = dowWildcard;
  }

  public static @NotNull CronExpression parse(@NotNull String expression) {
    var parts = expression.trim().split("\\s+");
    if (parts.length != 5) {
      throw new IllegalArgumentException("Cron expression must have 5 fields: " + expression);
    }
    var minutes = parseField(parts[0], 0, 59, false);
    var hours = parseField(parts[1], 0, 23, false);
    var dom = parseField(parts[2], 1, 31, false);
    var months = parseField(parts[3], 1, 12, false);
    var dow = parseField(parts[4], 0, 7, true);
    // Sunday can be written as either 0 or 7; normalize 7 -> 0.
    if (dow.get(7)) {
      dow.set(0);
      dow.clear(7);
    }
    return new CronExpression(
        minutes, hours, dom, months, dow, parts[2].startsWith("*"), parts[4].startsWith("*"));
  }

  private static @NotNull BitSet parseField(
      @NotNull String field, int min, int max, boolean dayOfWeek) {
    var bits = new BitSet(max + 1);
    for (var item : field.split(",", -1)) {
      var trimmed = item.trim();
      if (trimmed.isEmpty()) {
        throw new IllegalArgumentException("Empty cron field item");
      }
      var slash = trimmed.indexOf('/');
      String rangePart;
      int step = 1;
      if (slash >= 0) {
        rangePart = trimmed.substring(0, slash);
        var stepText = trimmed.substring(slash + 1);
        try {
          step = Integer.parseInt(stepText);
        } catch (NumberFormatException e) {
          throw new IllegalArgumentException("Invalid cron step: " + trimmed);
        }
        if (step <= 0) {
          throw new IllegalArgumentException("Cron step must be positive: " + trimmed);
        }
      } else {
        rangePart = trimmed;
      }
      int from;
      int to;
      if (rangePart.equals("*")) {
        from = min;
        to = max;
      } else if (rangePart.contains("-")) {
        var bounds = rangePart.split("-", -1);
        if (bounds.length != 2) {
          throw new IllegalArgumentException("Invalid cron range: " + trimmed);
        }
        from = parseValue(bounds[0], min, max);
        to = parseValue(bounds[1], min, max);
        if (from > to) {
          throw new IllegalArgumentException("Invalid cron range: " + trimmed);
        }
      } else {
        from = parseValue(rangePart, min, max);
        // "5/10" means starting at 5 through max with step 10
        to = slash >= 0 ? max : from;
      }
      for (int value = from; value <= to; value += step) {
        bits.set(dayOfWeek && value == 7 ? 0 : value);
      }
    }
    return bits;
  }

  private static int parseValue(@NotNull String text, int min, int max) {
    int value;
    try {
      value = Integer.parseInt(text.trim());
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("Invalid cron value: " + text);
    }
    if (value < min || value > max) {
      throw new IllegalArgumentException(
          "Cron value out of range [" + min + ", " + max + "]: " + text);
    }
    return value;
  }

  public boolean matches(@NotNull ZonedDateTime time) {
    if (!minutes.get(time.getMinute())
        || !hours.get(time.getHour())
        || !months.get(time.getMonthValue())) {
      return false;
    }
    var domMatch = daysOfMonth.get(time.getDayOfMonth());
    var dowMatch = daysOfWeek.get(time.getDayOfWeek().getValue() % 7);
    if (domWildcard || dowWildcard) {
      return domMatch && dowMatch;
    }
    // Standard cron: when both day fields are restricted, either may match.
    return domMatch || dowMatch;
  }

  /**
   * Returns the next matching minute strictly after {@code from}, or {@code null} if none within 4
   * years.
   */
  public @Nullable ZonedDateTime nextAfter(@NotNull ZonedDateTime from) {
    var candidate = from.withSecond(0).withNano(0).plusMinutes(1);
    for (int i = 0; i < MAX_SEARCH_MINUTES; i++) {
      if (matches(candidate)) {
        return candidate;
      }
      candidate = candidate.plusMinutes(1);
    }
    return null;
  }
}
