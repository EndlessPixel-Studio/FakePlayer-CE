package io.github.hello09x.fakeplayer.core.util;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** 假人行走相关的落点计算 */
public final class WalkUtils {

  /** "目标周围无落脚点" 的短期缓存, 避免多个假人重复扫描同一片区域。 只缓存 null 结果 (与玩家位置偏好无关); 找到落点不入缓存, 因为最优落点依赖玩家高度。 */
  private static final ConcurrentMap<BlockKey, Long> NO_STAND_CACHE = new ConcurrentHashMap<>();

  private static final long NO_STAND_TTL_MS = 10_000L;
  private static final int CACHE_MAX_ENTRIES = 2048;

  /** 目标周围 2 格内的候选偏移, 按近到远排序 */
  private static final int[][] OFFSETS = {
    {1, 0}, {-1, 0}, {0, 1}, {0, -1},
    {1, 1}, {-1, -1}, {1, -1}, {-1, 1},
    {2, 0}, {-2, 0}, {0, 2}, {0, -2},
    {2, 1}, {2, -1}, {-2, 1}, {-2, -1},
    {1, 2}, {-1, 2}, {1, -2}, {-1, -2}
  };

  private WalkUtils() {}

  /**
   * 在目标方块周围寻找可站立的落点 (地面有支撑, 且脚与头部空间可通过)
   *
   * @param player 假人, 用于优先选择与当前落脚高度相近的位置
   * @param target 目标方块
   * @return 落点, 目标周围不存在可站立位置时返回 null
   */
  public static @Nullable Location findStandLocation(
      @Nullable Player player, @Nullable Block target) {
    if (target == null || player == null) {
      return null;
    }
    var world = target.getWorld();
    var key = new BlockKey(world.getUID(), target.getX(), target.getY(), target.getZ());
    var cachedAt = NO_STAND_CACHE.get(key);
    if (cachedAt != null) {
      if (System.currentTimeMillis() - cachedAt < NO_STAND_TTL_MS) {
        return null;
      }
      NO_STAND_CACHE.remove(key, cachedAt);
    }

    // 先按严格约束找; 找不到再放宽约束取次优落点 (借鉴 Baritone 的退化路径思想)
    var best = searchStand(world, target, player, 14D, 1.5D);
    if (best == null) {
      best = searchStand(world, target, player, 26D, 4D);
    }
    if (best == null) {
      if (NO_STAND_CACHE.size() >= CACHE_MAX_ENTRIES) {
        NO_STAND_CACHE.clear();
      }
      NO_STAND_CACHE.put(key, System.currentTimeMillis());
    }
    return best;
  }

  /**
   * 按给定约束扫描落点。评分用 octile 水平距离 + 非对称 Y 代价:
   * 向上要跳更贵, 向下落更便宜 (借鉴 Baritone 的 GoalXZ / GoalYLevel 启发式, 独立实现)。
   */
  private static @Nullable Location searchStand(
      World world, Block target, Player player, double maxHorizontalSq, double maxHeightDiff) {
    var targetCenter = target.getLocation().add(0.5, 0.5, 0.5);
    var playerY = player.getLocation().getY();
    var best = (Location) null;
    var bestScore = Double.MAX_VALUE;
    for (var offset : OFFSETS) {
      var sx = target.getX() + offset[0];
      var sz = target.getZ() + offset[1];
      var startY = Math.min(target.getY() + 3, world.getMaxHeight() - 2);
      var minY = Math.max(target.getY() - 4, world.getMinHeight());
      for (var sy = startY; sy >= minY; sy--) {
        var ground = world.getBlockAt(sx, sy, sz);
        var feet = world.getBlockAt(sx, sy + 1, sz);
        var head = world.getBlockAt(sx, sy + 2, sz);
        if ((ground.getType().isSolid() || ground.isLiquid()) && passable(feet) && passable(head)) {
          var candidate = new Location(world, sx + 0.5, sy + 1, sz + 0.5);
          var dx = Math.abs(candidate.getX() - targetCenter.getX());
          var dz = Math.abs(candidate.getZ() - targetCenter.getZ());
          var horizontalSq = dx * dx + dz * dz;
          if (horizontalSq > maxHorizontalSq) {
            continue;
          }
          var dy = candidate.getY() - playerY;
          if (Math.abs(dy) > maxHeightDiff) {
            continue;
          }
          // 落点相对目标的高度也计入, 避免选到目标正上方/正下方很远的平台
          var targetDy = candidate.getY() - targetCenter.getY();
          if (Math.abs(targetDy) > maxHeightDiff) {
            continue;
          }
          // octile: 对角按 √2 计, 直线按 1 计; 比纯欧氏更贴近网格行走代价
          var diagonal = Math.min(dx, dz);
          var straight = Math.max(dx, dz) - diagonal;
          var score = diagonal * 1.41421D + straight;
          // Y 非对称: 相对玩家向上跳代价高 (×2), 向下落代价低 (×1)
          score += dy > 0 ? dy * 2D : -dy;
          if (score < bestScore) {
            bestScore = score;
            best = candidate;
          }
          break;
        }
      }
    }
    return best;
  }

  /** 方块是否可以穿过 (空气或液体) */
  public static boolean passable(Block block) {
    return block.isEmpty() || block.isLiquid();
  }

  /** 该世界坐标是否在可活动的高度范围内 */
  public static boolean withinHeight(World world, double y) {
    return y >= world.getMinHeight() && y <= world.getMaxHeight() - 2;
  }

  private record BlockKey(UUID world, int x, int y, int z) {}
}
