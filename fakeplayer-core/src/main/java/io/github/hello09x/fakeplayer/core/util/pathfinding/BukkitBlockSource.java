package io.github.hello09x.fakeplayer.core.util.pathfinding;

import io.github.hello09x.fakeplayer.core.util.WalkUtils;
import org.bukkit.World;
import org.jetbrains.annotations.NotNull;

/** 基于 Bukkit World 的方块源, 调用方必须在实体/区域线程使用。 */
public final class BukkitBlockSource implements AStarPathfinder.BlockSource {

  private final World world;

  public BukkitBlockSource(@NotNull World world) {
    this.world = world;
  }

  @Override
  public boolean isStandable(int x, int y, int z) {
    if (y < world.getMinHeight() || y >= world.getMaxHeight() - 2) {
      return false;
    }
    var ground = world.getBlockAt(x, y, z);
    var feet = world.getBlockAt(x, y + 1, z);
    var head = world.getBlockAt(x, y + 2, z);
    return (ground.getType().isSolid() || ground.isLiquid())
        && WalkUtils.passable(feet)
        && WalkUtils.passable(head);
  }

  @Override
  public boolean passable(int x, int y, int z) {
    if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
      return false;
    }
    return WalkUtils.passable(world.getBlockAt(x, y, z));
  }

  @Override
  public boolean isLiquid(int x, int y, int z) {
    if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
      return false;
    }
    return world.getBlockAt(x, y, z).isLiquid();
  }
}
