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
    var overnight = startTime != null && endTime != null && startTime.isAfter(endTime);
    if (!weekdays.isEmpty()) {
      // 跨午夜时段归属开始日: 周一 22:00-06:00 的凌晨段是周二 00:00-06:00 而非周一凌晨
      var effectiveDay = overnight && time.isBefore(endTime) ? day.minus(1) : day;
      if (!weekdays.contains(effectiveDay)) {
        return false;
      }
    }
    if (startTime != null && endTime != null && !startTime.equals(endTime)) {
      // 结束时间不包含, 支持跨午夜时段 (如 22:00-06:00)
      var inRange =
          overnight
              ? !time.isBefore(startTime) || time.isBefore(endTime)
              : !time.isBefore(startTime) && time.isBefore(endTime);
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
    if (minTps >= 0 || maxTps >= 0) {
      // NaN 参与大小比较恒为 false, 必须显式拒绝非有限 TPS, 否则会绕过 min-tps/max-tps 限制
      if (!Double.isFinite(tps)) {
        return false;
      }
      if (minTps >= 0 && tps < minTps) {
        return false;
      }
      if (maxTps >= 0 && tps > maxTps) {
        return false;
      }
    }
    return true;
  }
}
