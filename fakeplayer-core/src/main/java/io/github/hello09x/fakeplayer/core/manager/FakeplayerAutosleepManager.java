package io.github.hello09x.fakeplayer.core.manager;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.devtools.core.utils.BlockUtils;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.constant.MetadataKeys;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.World;
import org.bukkit.block.data.type.Bed;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** 夜晚时让开启了自动睡觉的假人自己找床上床 */
@Singleton
public class FakeplayerAutosleepManager {

  /** 主世界夜晚的时间区间 (tick) */
  private static final long NIGHT_START = 12542L;

  private static final long NIGHT_END = 23458L;
  private static final long CHECK_INTERVAL_TICKS = 100L;
  private static final int BED_RANGE = 4;

  /** 只记录启用了自动睡觉的假人, 避免每 5 秒给所有假人都调度一次实体任务 */
  private final Map<UUID, Player> autosleeping = new ConcurrentHashMap<>();

  @Inject
  public FakeplayerAutosleepManager() {}

  /** 注册周期检查任务; 未启用自动睡觉时只做一次空集合判断 */
  public void start() {
    Schedulers.globalTimer(
        Main.getInstance(), CHECK_INTERVAL_TICKS, CHECK_INTERVAL_TICKS, this::tick);
  }

  public boolean isAutosleep(@NotNull Player fake) {
    return MetadataKeys.hasFlag(fake, MetadataKeys.AUTOSLEEP);
  }

  public void setAutosleep(@NotNull Player target, boolean autosleep) {
    MetadataKeys.setFlag(target, MetadataKeys.AUTOSLEEP, autosleep);
    if (autosleep) {
      this.autosleeping.put(target.getUniqueId(), target);
    } else {
      this.autosleeping.remove(target.getUniqueId(), target);
    }
  }

  /** 遍历走全局区域线程, 判断与上床都回到假人自己的区域线程 (Folia 兼容) */
  private void tick() {
    if (this.autosleeping.isEmpty()) {
      return;
    }
    for (var entry : this.autosleeping.entrySet()) {
      var fake = entry.getValue();
      if (!fake.isOnline()) {
        this.autosleeping.remove(entry.getKey(), fake);
        continue;
      }
      Schedulers.entity(
          Main.getInstance(),
          fake,
          () -> {
            if (!this.autosleeping.containsKey(entry.getKey())) {
              return;
            }
            if (!this.isAutosleep(fake)) {
              this.autosleeping.remove(entry.getKey(), fake);
              return;
            }
            if (!fake.isSleeping()) {
              this.sleepIfNight(fake);
            }
          });
    }
  }

  private void sleepIfNight(@NotNull Player fake) {
    var world = fake.getWorld();
    if (world.getEnvironment() != World.Environment.NORMAL) {
      return;
    }
    var time = world.getTime();
    if (time < NIGHT_START || time > NIGHT_END) {
      return;
    }

    var bed =
        BlockUtils.getNearbyBlock(
            fake.getLocation(),
            BED_RANGE,
            block -> {
              if (!(block.getBlockData() instanceof Bed data)) {
                return false;
              }
              return !data.isOccupied() && data.getPart() == Bed.Part.HEAD;
            });
    if (bed == null) {
      return;
    }

    fake.sleep(bed.getLocation(), false);
  }
}
