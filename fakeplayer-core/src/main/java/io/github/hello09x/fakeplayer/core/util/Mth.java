package io.github.hello09x.fakeplayer.core.util;

import org.apache.commons.lang3.StringUtils;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;

public class Mth {

  /**
   * 把坐标格式化为 {@code 世界名: x, y, z} (各轴向下取整到 0.5)。
   *
   * <p>原先在 ListCommand 与 SpawnCommand 中各有一份逐字相同的实现, 统一到这里。
   */
  public static @NotNull String toLocationString(@NotNull Location location) {
    return location.getWorld().getName()
        + ": "
        + StringUtils.joinWith(
            ", ",
            floor(location.getX(), 0.5),
            floor(location.getY(), 0.5),
            floor(location.getZ(), 0.5));
  }

  /**
   * 将 num 以 base 向下取整
   *
   * <ul>
   *   <li>3.0, 0.5 -> 3.0
   *   <li>3.1, 0.5 -> 3.0
   *   <li>3.6, 0.5 -> 3.5
   * </ul>
   *
   * @param num 数
   * @param base 基数
   * @return 取整后的数
   */
  public static double floor(double num, double base) {
    if (num % base == 0) {
      return num;
    }
    return Math.floor(num / base) * base;
  }

  /**
   * 将一个数约束在范围以内
   *
   * @param value 数
   * @param min 最小值
   * @param max 最大值
   * @return 约束后的数
   */
  public static float clamp(float value, float min, float max) {
    return value < min ? min : Math.min(value, max);
  }
}
