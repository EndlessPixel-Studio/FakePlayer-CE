package io.github.hello09x.fakeplayer.core.util.pathfinding;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 轻量级方块 A* 寻路。纯 Java 实现, 不依赖 Bukkit, 便于单元测试。
 *
 * <p>节点是可站立位置 (脚下方块坐标), 边包括水平行走、上台阶、下落和涉水。
 * 启发式用 octile 水平距离 + 非对称 Y 代价 (向上贵、向下便宜), 思路参考 Baritone,
 * 但为独立实现。搜索有节点数与时间预算, 超时返回离目标最近的退化路径。
 */
public final class AStarPathfinder {

  private static final int MAX_FALL = 4;
  private static final double COST_INF = 1e6;
  private static final double MIN_IMPROVEMENT = 0.01;
  private static final int[][] HORIZONTAL = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

  /** 方块查询接口, 由调用方在合法的实体/区域线程实现。 */
  public interface BlockSource {
    /** 该位置能否作为落脚点: 脚下方块可支撑, 脚与头所在方块可通行。 */
    boolean isStandable(int x, int y, int z);

    /** 该方块是否可通行 (空气或液体)。 */
    boolean passable(int x, int y, int z);

    /** 该位置是否为液体 (涉水代价更高)。 */
    boolean isLiquid(int x, int y, int z);
  }

  /** 一个可站立位置: 脚下方块坐标。实体脚位于 (x+0.5, y+1, z+0.5)。 */
  public record Node(int x, int y, int z) {}

  /** 搜索结果。path 为从起点到终点的落脚点序列 (含终点); complete 表示是否真正到达终点。 */
  public record Result(@NotNull List<Node> path, boolean complete, int visited) {}

  private AStarPathfinder() {}

  public static @NotNull Result find(
      @NotNull BlockSource source,
      @NotNull Node start,
      @NotNull Node goal,
      int maxNodes,
      long timeBudgetNanos) {
    if (!source.isStandable(start.x(), start.y(), start.z())
        || !source.isStandable(goal.x(), goal.y(), goal.z())) {
      return new Result(List.of(), false, 0);
    }

    var deadline = System.nanoTime() + timeBudgetNanos;
    var open = new PriorityQueue<Scored>(Comparator.comparingDouble(Scored::f));
    var gScore = new HashMap<Long, Double>();
    var cameFrom = new HashMap<Long, Node>();
    var visited = new HashSet<Long>();

    var startKey = key(start);
    gScore.put(startKey, 0D);
    open.add(new Scored(start, heuristic(start, goal)));

    var best = start;
    var bestH = heuristic(start, goal);
    var count = 0;

    while (!open.isEmpty() && count < maxNodes) {
      var current = open.poll().node();
      var currentKey = key(current);
      if (!visited.add(currentKey)) {
        continue;
      }
      count++;

      var h = heuristic(current, goal);
      if (h < bestH) {
        bestH = h;
        best = current;
      }
      if (current.equals(goal)) {
        return new Result(reconstruct(cameFrom, currentKey, current), true, count);
      }
      if ((count & 63) == 0 && System.nanoTime() > deadline) {
        break;
      }

      var g = gScore.get(currentKey);
      for (var neighbor : neighbors(source, current)) {
        var nk = key(neighbor);
        if (visited.contains(nk)) {
          continue;
        }
        var tentative = g + stepCost(source, current, neighbor);
        var known = gScore.get(nk);
        if (known != null && known - tentative <= MIN_IMPROVEMENT) {
          continue;
        }
        gScore.put(nk, tentative);
        cameFrom.put(nk, current);
        var nh = heuristic(neighbor, goal);
        open.add(new Scored(neighbor, tentative + nh));
      }
    }

    // 超时或预算耗尽: 返回离目标最近的退化路径
    if (best.equals(start)) {
      return new Result(List.of(), false, count);
    }
    return new Result(reconstruct(cameFrom, key(best), best), false, count);
  }

  private static @NotNull List<Node> neighbors(@NotNull BlockSource source, @NotNull Node n) {
    var result = new ArrayList<Node>();
    for (var dir : HORIZONTAL) {
      var nx = n.x() + dir[0];
      var nz = n.z() + dir[1];
      // 上台阶: 目标高一格, 且当前头顶有空间可跳起
      if (source.passable(n.x(), n.y() + 2, n.z())
          && source.isStandable(nx, n.y() + 1, nz)) {
        result.add(new Node(nx, n.y() + 1, nz));
      }
      // 平走
      if (source.isStandable(nx, n.y(), nz)) {
        result.add(new Node(nx, n.y(), nz));
      }
      // 下落: 最多 MAX_FALL 格, 中途被墙挡住则停止
      for (var fall = 1; fall <= MAX_FALL; fall++) {
        var ny = n.y() - fall;
        if (source.isStandable(nx, ny, nz)) {
          result.add(new Node(nx, ny, nz));
          if (source.isLiquid(nx, ny + 1, nz)) {
            break;
          }
        } else if (!source.passable(nx, ny + 1, nz)) {
          break;
        }
      }
    }
    return result;
  }

  private static double stepCost(@NotNull BlockSource source, @NotNull Node from, @NotNull Node to) {
    var cost = 0D;
    if (to.y() > from.y()) {
      cost += 2D * (to.y() - from.y()); // 向上跳更贵
    } else if (to.y() < from.y()) {
      cost += 0.5D * (from.y() - to.y()); // 下落便宜
    }
    if (source.isLiquid(to.x(), to.y() + 1, to.z())) {
      cost += 2D; // 涉水
    }
    return Math.max(cost, 1D);
  }

  /** octile 水平距离 + 非对称 Y 代价。 */
  private static double heuristic(@NotNull Node a, @NotNull Node b) {
    var dx = Math.abs(a.x() - b.x());
    var dz = Math.abs(a.z() - b.z());
    var diagonal = Math.min(dx, dz);
    var straight = Math.max(dx, dz) - diagonal;
    var horizontal = diagonal * 1.41421D + straight;
    var dy = a.y() - b.y();
    return horizontal + (dy > 0 ? dy * 0.5D : -dy * 2D);
  }

  private static @NotNull List<Node> reconstruct(
      @NotNull Map<Long, Node> cameFrom, long endKey, @NotNull Node end) {
    var path = new ArrayDeque<Node>();
    var cursor = end;
    path.addFirst(cursor);
    var guard = 0;
    while (cameFrom.containsKey(key(cursor)) && guard++ < 100000) {
      cursor = cameFrom.get(key(cursor));
      path.addFirst(cursor);
    }
    return List.copyOf(path);
  }

  private static long key(@NotNull Node n) {
    // 坐标用 26 位编码 (足够覆盖 MC 世界范围), 打包进一个 long
    return (((long) n.x() & 0x3FFFFFF) << 52)
        | (((long) n.y() & 0x3FFFFFF) << 26)
        | ((long) n.z() & 0x3FFFFFF);
  }

  private record Scored(Node node, double f) {}
}
