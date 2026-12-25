package io.github.hello09x.fakeplayer.core.util.pathfinding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.hello09x.fakeplayer.core.util.pathfinding.AStarPathfinder.BlockSource;
import io.github.hello09x.fakeplayer.core.util.pathfinding.AStarPathfinder.Node;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class AStarPathfinderTest {

  /** 测试用方块源: 地面 y=0 是实心, 其余为空; blocked 里的 (x,z) 在 y=1 放一碗障碍。 */
  private static final class FlatSource implements BlockSource {
    private final Set<String> blocked = new HashSet<>();
    private final Set<String> water = new HashSet<>();
    private final Set<String> ground = new HashSet<>();

    void block(int x, int z) {
      blocked.add(x + "," + z);
    }

    void water(int x, int z) {
      water.add(x + "," + z);
    }

    void ground(int x, int z) {
      ground.add(x + "," + z);
    }

    private boolean isWall(int x, int y, int z) {
      return y == 1 && blocked.contains(x + "," + z);
    }

    @Override
    public boolean passable(int x, int y, int z) {
      return !isWall(x, y, z);
    }

    @Override
    public boolean isLiquid(int x, int y, int z) {
      return y == 1 && water.contains(x + "," + z);
    }

    @Override
    public boolean isStandable(int x, int y, int z) {
      if (y == 0 && (ground.isEmpty() || ground.contains(x + "," + z))) {
        return passable(x, 1, z) && passable(x, 2, z);
      }
      // 额外支撑层 (测试上台阶/下落)
      if (ground.contains(x + "," + z + "@" + y)) {
        return passable(x, y + 1, z) && passable(x, y + 2, z);
      }
      return false;
    }
  }

  private static AStarPathfinder.Result find(BlockSource source, Node start, Node goal) {
    return AStarPathfinder.find(source, start, goal, 20000, TimeUnit.SECONDS.toNanos(2));
  }

  @Test
  void flatGroundFindsDirectPath() {
    var source = new FlatSource();
    var result = find(source, new Node(0, 0, 0), new Node(5, 0, 0));
    assertTrue(result.complete());
    assertEquals(new Node(5, 0, 0), result.path().get(result.path().size() - 1));
    assertTrue(result.path().size() >= 6);
  }

  @Test
  void detoursAroundWall() {
    var source = new FlatSource();
    // 在 x=2 处竖一道墙 (z=0), 必须绕行
    for (var z = -1; z <= 1; z++) {
      source.block(2, z);
    }
    var result = find(source, new Node(0, 0, 0), new Node(4, 0, 0));
    assertTrue(result.complete());
    // 路径里不能出现墙里的落脚点
    for (var node : result.path()) {
      assertFalse(node.x() == 2 && Math.abs(node.z()) <= 1);
    }
  }

  @Test
  void noPathWhenFullyEnclosed() {
    var source = new FlatSource();
    // 用墙把起点完全围住
    source.block(1, 0);
    source.block(-1, 0);
    source.block(0, 1);
    source.block(0, -1);
    source.block(1, 1);
    source.block(1, -1);
    source.block(-1, 1);
    source.block(-1, -1);
    var result = find(source, new Node(0, 0, 0), new Node(10, 0, 0));
    assertFalse(result.complete());
  }

  @Test
  void unreachableGoalReturnsEmpty() {
    var source = new FlatSource();
    // 把终点设为墙, 该格不可站立
    source.block(50, 0);
    var result = find(source, new Node(0, 0, 0), new Node(50, 0, 0));
    assertFalse(result.complete());
    assertTrue(result.path().isEmpty());
  }

  @Test
  void expiredTimeBudgetStopsBeforeExpandingManyNodes() {
    var source = new FlatSource();
    // 预算已耗尽时, 旧实现每 64 个节点才检查一次 deadline, 会多跑 64 个节点 (上千次方块查询)
    var result = AStarPathfinder.find(source, new Node(0, 0, 0), new Node(50, 0, 0), 20000, -1);
    assertFalse(result.complete());
    assertTrue(result.visited() <= 2, "expired budget visited " + result.visited() + " nodes");
  }

  @Test
  void coordinatesFourThousandBlocksApartDoNotCollide() {
    var source = new FlatSource();
    var goal = new Node(4096, 0, 0);
    var result = find(source, new Node(0, 0, 0), goal);
    assertTrue(result.complete());
    assertEquals(goal, result.path().get(result.path().size() - 1));
  }

  @Test
  void negativeCoordinatesAreDistinguished() {
    var source = new FlatSource();
    var goal = new Node(-1, 0, 0);
    var result = find(source, new Node(4095, 0, 0), goal);
    assertTrue(result.complete());
    assertEquals(goal, result.path().get(result.path().size() - 1));
  }

  @Test
  void waterAddsCostButStillPassable() {
    var source = new FlatSource();
    source.water(2, 0);
    var result = find(source, new Node(0, 0, 0), new Node(4, 0, 0));
    assertTrue(result.complete());
  }
}
