package io.github.hello09x.fakeplayer.core.manager;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.constant.MetadataKeys;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.util.BlockUtils;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.Locale;
import net.kyori.adventure.util.Ticks;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemBreakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

/**
 * @author tanyaofei
 * @since 2024/8/11
 */
@Singleton
public class FakeplayerAutofishManager implements Listener {

  private final FakeplayerManager manager;
  private final ActionManager actionManager;
  private final FakeplayerConfig config;
  private final FakeplayerReplenishManager replenishManager;

  @Inject
  public FakeplayerAutofishManager(
      FakeplayerManager manager,
      ActionManager actionManager,
      FakeplayerConfig config,
      FakeplayerReplenishManager replenishManager) {
    this.manager = manager;
    this.actionManager = actionManager;
    this.config = config;
    this.replenishManager = replenishManager;
  }

  public boolean isAutofish(@NotNull Player fake) {
    return MetadataKeys.hasFlag(fake, MetadataKeys.AUTOFISH);
  }

  public void setAutofish(@NotNull Player target, boolean autofish) {
    MetadataKeys.setFlag(target, MetadataKeys.AUTOFISH, autofish);
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
  public void autoFishing(@NotNull PlayerFishEvent event) {
    var player = event.getPlayer();
    if (manager.isNotFake(player) || !isAutofish(player)) {
      return;
    }
    if (event.getState() == PlayerFishEvent.State.BITE) {
      Schedulers.entityLater(
          Main.getInstance(),
          player,
          1,
          () -> {
            if (config.isAutofishRestockRod()) {
              restockRod(player);
            }
            actionManager.setAction(player, ActionType.USE, ActionSetting.once());
            Schedulers.entityLater(
                Main.getInstance(),
                player,
                Ticks.TICKS_PER_SECOND,
                () -> actionManager.setAction(player, ActionType.USE, ActionSetting.once()));
          });
    } else if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH
        && config.isAutofishStoreCatch()) {
      Schedulers.entityLater(Main.getInstance(), player, 2L, () -> storeCatch(player));
    }
  }

  @EventHandler(priority = EventPriority.MONITOR)
  public void onRodBreak(@NotNull PlayerItemBreakEvent event) {
    if (event.getBrokenItem().getType() != Material.FISHING_ROD || !config.isAutofishRestockRod()) {
      return;
    }
    var player = event.getPlayer();
    if (manager.isNotFake(player) || !isAutofish(player)) {
      return;
    }
    Schedulers.entityLater(Main.getInstance(), player, 1L, () -> restockRod(player));
  }

  /** 鱼竿损坏或消失时从背包或附近容器补竿。 */
  private void restockRod(@NotNull Player player) {
    if (!player.isOnline()) {
      return;
    }
    var inventory = player.getInventory();
    if (inventory.getItemInMainHand().getType() == Material.FISHING_ROD) {
      return;
    }
    for (int slot = 0; slot < 36; slot++) {
      var item = inventory.getItem(slot);
      if (item != null && item.getType() == Material.FISHING_ROD) {
        inventory.setHeldItemSlot(slot);
        return;
      }
    }
    replenishManager.replenishFromNearbyChest(
        player, EquipmentSlot.HAND, new ItemStack(Material.FISHING_ROD));
  }

  /** 背包空格不足时把鱼获存进附近的箱子。 */
  private void storeCatch(@NotNull Player player) {
    if (!player.isOnline()) {
      return;
    }
    var inventory = player.getInventory();
    var empty = 0;
    for (int slot = 0; slot < 36; slot++) {
      var item = inventory.getItem(slot);
      if (item == null || item.getType().isAir()) {
        empty++;
      }
    }
    if (empty > config.getAutofishFullInventoryThreshold()) {
      return;
    }
    var chests = BlockUtils.getNearbyBlocks(player.getLocation(), 4, Material.CHEST);
    for (var block : chests) {
      if (!(block.getState() instanceof org.bukkit.block.Chest chest)) {
        continue;
      }
      var box = chest.getBlockInventory();
      for (int slot = 0; slot < 36; slot++) {
        var item = inventory.getItem(slot);
        if (item == null || !isCatch(item.getType())) {
          continue;
        }
        var leftover = box.addItem(item.clone());
        if (leftover.isEmpty()) {
          inventory.setItem(slot, null);
        } else {
          item.setAmount(leftover.values().iterator().next().getAmount());
        }
      }
      return;
    }
  }

  private static boolean isCatch(@NotNull Material material) {
    var name = material.name().toLowerCase(Locale.ROOT);
    return name.endsWith("_fish") || name.equals("cod") || name.equals("salmon");
  }
}
