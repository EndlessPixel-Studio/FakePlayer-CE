package io.github.endlesspixel.fakeplayer.core.autoschedule;

/** 自动调度档位: 目标数量 = count + floor(在线真人数 * per-player), 再由 max 封顶。 */
public record AutoScheduleProfile(String name, int count, double perPlayer, int max) {

  public AutoScheduleProfile {
    count = Math.max(0, count);
    perPlayer = Math.max(0D, perPlayer);
    max = Math.max(0, max);
  }

  public int target(int onlinePlayers) {
    var base = (long) count + (long) Math.floor(Math.max(0, onlinePlayers) * perPlayer);
    if (max > 0) {
      base = Math.min(base, max);
    }
    return (int) Math.max(0L, Math.min(Integer.MAX_VALUE, base));
  }
}
