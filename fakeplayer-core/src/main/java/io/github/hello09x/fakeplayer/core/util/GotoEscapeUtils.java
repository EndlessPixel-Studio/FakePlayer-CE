package io.github.hello09x.fakeplayer.core.util;

import java.util.ArrayList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.jetbrains.annotations.NotNull;

/** GOTO 的可选挖掘脱困能力，走 Bukkit 方块破坏事件以尊重保护插件。 */
public final class GotoEscapeUtils {

  private static final BlockFace[] AROUND = {
    BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.UP
  };

  private GotoEscapeUtils() {}

  /** 目标附近没有落脚点时，尝试挖掉目标或周围方块，直到出现可用落点。 */
  public static boolean tryDigForStand(@NotNull Player fake, @NotNull Block target) {
    var candidates = new ArrayList<Block>();
    if (target.getType().isSolid()) {
      candidates.add(target);
    }
    for (var face : AROUND) {
      var block = target.getRelative(face);
      if (block.getType().isSolid()) {
        candidates.add(block);
      }
    }
    for (var block : candidates) {
      if (breakBlock(fake, block) && WalkUtils.findStandLocation(fake, target) != null) {
        return true;
      }
    }
    return false;
  }

  /** 假人运行期卡住时，挖掉正前方或上方一格的阻挡方块。 */
  public static boolean tryDigObstacle(
      @NotNull Player fake, @NotNull Location location, double dx, double dz) {
    var horizontal = Math.sqrt(dx * dx + dz * dz);
    if (horizontal <= 0.001) {
      return false;
    }
    var front = location.clone().add(dx / horizontal * 0.7, 0, dz / horizontal * 0.7).getBlock();
    if (front.getType().isSolid() && breakBlock(fake, front)) {
      return true;
    }
    var above = front.getRelative(BlockFace.UP);
    return above.getType().isSolid() && breakBlock(fake, above);
  }

  private static boolean breakBlock(@NotNull Player fake, @NotNull Block block) {
    var type = block.getType();
    if (type.isAir() || type == Material.BEDROCK || type == Material.BARRIER) {
      return false;
    }
    var event = new BlockBreakEvent(block, fake);
    Bukkit.getPluginManager().callEvent(event);
    if (event.isCancelled()) {
      return false;
    }
    block.breakNaturally(fake.getInventory().getItemInMainHand());
    return true;
  }
}
