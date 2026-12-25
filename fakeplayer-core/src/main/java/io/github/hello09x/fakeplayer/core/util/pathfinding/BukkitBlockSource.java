package io.github.hello09x.fakeplayer.core.util.pathfinding;

import io.github.hello09x.fakeplayer.core.util.WalkUtils;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

/**
 * 基于 Bukkit World 的方块源, 调用方必须在实体/区域线程使用。
 *
 * <p>一次 A* 搜索会反复查询相邻格子的支撑、通行与液体状态, 这里按实例缓存查询结果; 每次搜索都会创建新实例, 因此不会读到旧方块状态。
 */
public final class BukkitBlockSource implements AStarPathfinder.BlockSource {

  private final World world;
  private final int minHeight;
  private final Map<Long, Boolean> standableCache = new HashMap<>();
  private final Map<Long, Boolean> passableCache = new HashMap<>();
  private final Map<Long, Boolean> liquidCache = new HashMap<>();

  public BukkitBlockSource(@NotNull World world) {
    this.world = world;
    this.minHeight = world.getMinHeight();
  }

  @Override
  public boolean isStandable(int x, int y, int z) {
    if (y < minHeight || y >= world.getMaxHeight() - 2) {
      return false;
    }
    var key = key(x, y, z);
    var cached = standableCache.get(key);
    if (cached != null) {
      return cached;
    }
    var ground = world.getBlockAt(x, y, z);
    var feet = world.getBlockAt(x, y + 1, z);
    var head = world.getBlockAt(x, y + 2, z);
    var result =
        (ground.getType().isSolid() || ground.isLiquid())
            && WalkUtils.passable(feet)
            && WalkUtils.passable(head);
    standableCache.put(key, result);
    return result;
  }

  @Override
  public boolean passable(int x, int y, int z) {
    if (y < minHeight || y >= world.getMaxHeight()) {
      return false;
    }
    var key = key(x, y, z);
    var cached = passableCache.get(key);
    if (cached != null) {
      return cached;
    }
    var result = WalkUtils.passable(world.getBlockAt(x, y, z));
    passableCache.put(key, result);
    return result;
  }

  @Override
  public boolean isLiquid(int x, int y, int z) {
    if (y < minHeight || y >= world.getMaxHeight()) {
      return false;
    }
    var key = key(x, y, z);
    var cached = liquidCache.get(key);
    if (cached != null) {
      return cached;
    }
    var result = world.getBlockAt(x, y, z).isLiquid();
    liquidCache.put(key, result);
    return result;
  }

  /** 26 位 x、26 位 z 与相对世界最低高度的 12 位 y; 单个维度最大高度差不超过 4096 格 */
  private long key(int x, int y, int z) {
    return (((long) x & 0x3FFFFFFL) << 38)
        | (((long) z & 0x3FFFFFFL) << 12)
        | ((y - minHeight) & 0xFFFL);
  }
}
