package io.github.hello09x.fakeplayer.core.manager;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.constant.MetadataKeys;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.NotNull;

/** 后台自动进食: 饱食度或生命值低于阈值时从背包取安全食物进食, 结束后切回原槽位。 */
@Singleton
public final class FakeplayerAutoEatManager implements Listener {

  private static final Set<Material> HARMFUL_FOODS =
      Set.of(Material.ROTTEN_FLESH, Material.POISONOUS_POTATO, Material.PUFFERFISH);
  private static final long COOLDOWN_MILLIS = 3000L;
  private static final long EAT_TICKS = 32L;

  private final FakeplayerManager manager;
  private final FakeplayerConfig config;
  private final ActionManager actionManager;
  private final Map<UUID, Long> lastEatAt = new ConcurrentHashMap<>();
  private final Set<UUID> eating = ConcurrentHashMap.newKeySet();
  private TaskHandle timer;

  @Inject
  public FakeplayerAutoEatManager(
      @NotNull FakeplayerManager manager,
      @NotNull FakeplayerConfig config,
      @NotNull ActionManager actionManager) {
    this.manager = manager;
    this.config = config;
    this.actionManager = actionManager;
  }

  public boolean isAutoEat(@NotNull Player fake) {
    return MetadataKeys.hasFlag(fake, MetadataKeys.AUTO_EAT);
  }

  public void setAutoEat(@NotNull Player target, boolean autoEat) {
    MetadataKeys.setFlag(target, MetadataKeys.AUTO_EAT, autoEat);
  }

  public void start() {
    stop();
    timer =
        Schedulers.globalTimer(
            Main.getInstance(), 20L, config.getAutoEatIntervalTicks(), this::checkAll);
  }

  public void stop() {
    if (timer != null) {
      timer.cancel();
      timer = null;
    }
    lastEatAt.clear();
    eating.clear();
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(@NotNull PlayerQuitEvent event) {
    var uuid = event.getPlayer().getUniqueId();
    lastEatAt.remove(uuid);
    eating.remove(uuid);
  }

  private void checkAll() {
    var hunger = config.getAutoEatHungerThreshold();
    var health = config.getAutoEatHealthThreshold();
    if (hunger <= 0 && health <= 0) {
      return;
    }
    for (var player : manager.getAll()) {
      // 实体操作必须调度到假人所在线程 (Folia)
      Schedulers.entity(Main.getInstance(), player, () -> check(player));
    }
  }

  private void check(@NotNull Player player) {
    if (!player.isOnline() || manager.isNotFake(player) || !isAutoEat(player)) {
      return;
    }
    var uuid = player.getUniqueId();
    var now = System.currentTimeMillis();
    if (eating.contains(uuid) || now - lastEatAt.getOrDefault(uuid, 0L) < COOLDOWN_MILLIS) {
      return;
    }
    var hunger = config.getAutoEatHungerThreshold();
    var health = config.getAutoEatHealthThreshold();
    var needsFood =
        (hunger > 0 && player.getFoodLevel() < hunger)
            || (health > 0 && player.getHealth() < health);
    if (!needsFood) {
      return;
    }
    var inventory = player.getInventory();
    var foodSlot = findFoodSlot(inventory);
    if (foodSlot < 0) {
      return;
    }

    var previousSlot = inventory.getHeldItemSlot();
    var previousUse = actionManager.getSettings(player).get(ActionType.USE);
    eating.add(uuid);
    lastEatAt.put(uuid, now);
    inventory.setHeldItemSlot(foodSlot);
    // 持续 USE 才会完成 Minecraft 的进食动画并消耗食物
    actionManager.setAction(player, ActionType.USE, ActionSetting.continuous());

    Schedulers.entityLater(
        Main.getInstance(),
        player,
        EAT_TICKS,
        () -> {
          if (player.isOnline()) {
            inventory.setHeldItemSlot(previousSlot);
            actionManager.setAction(
                player,
                ActionType.USE,
                previousUse == null ? ActionSetting.stop() : previousUse);
          }
          eating.remove(uuid);
        });
  }

  private int findFoodSlot(@NotNull PlayerInventory inventory) {
    for (int slot = 0; slot < 36; slot++) {
      var item = inventory.getItem(slot);
      if (item == null || !item.getType().isEdible()) {
        continue;
      }
      if (config.isAutoEatAvoidHarmfulFood() && HARMFUL_FOODS.contains(item.getType())) {
        continue;
      }
      return slot;
    }
    return -1;
  }
}
