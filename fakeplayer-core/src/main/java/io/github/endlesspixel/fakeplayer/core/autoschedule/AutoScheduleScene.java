package io.github.endlesspixel.fakeplayer.core.autoschedule;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 自动调度场景的匹配条件; 未设置的条件不参与匹配。 */
public record AutoScheduleScene(
    String name,
    String profile,
    @Nullable LocalTime startTime,
    @Nullable LocalTime endTime,
    @NotNull Set<DayOfWeek> weekdays,
    int minOnline,
    int maxOnline,
    double minTps,
    double maxTps) {

  public AutoScheduleScene {
    weekdays = weekdays == null ? Set.of() : Set.copyOf(weekdays);
    minOnline = Math.max(0, minOnline);
  }

  public boolean matches(
      @NotNull LocalTime time, @NotNull DayOfWeek day, int onlinePlayers, double tps) {
    if (!weekdays.isEmpty() && !weekdays.contains(day)) {
      return false;
    }
    if (startTime != null && endTime != null && !startTime.equals(endTime)) {
      // 结束时间不包含, 支持跨午夜时段 (如 22:00-06:00)
      var inRange =
          startTime.isBefore(endTime)
              ? !time.isBefore(startTime) && time.isBefore(endTime)
              : !time.isBefore(startTime) || time.isBefore(endTime);
      if (!inRange) {
        return false;
      }
    }
    if (onlinePlayers < minOnline) {
      return false;
    }
    if (maxOnline >= 0 && onlinePlayers > maxOnline) {
      return false;
    }
    if (minTps >= 0 && tps < minTps) {
      return false;
    }
    return !(maxTps >= 0 && tps > maxTps);
  }
}
