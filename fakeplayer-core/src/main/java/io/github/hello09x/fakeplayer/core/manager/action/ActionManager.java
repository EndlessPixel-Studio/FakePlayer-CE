package io.github.hello09x.fakeplayer.core.manager.action;

import com.google.common.base.Throwables;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionTicker;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Unmodifiable;

@Singleton
public class ActionManager {

  private static final Logger log = Main.getInstance().getLogger();

  private final Map<UUID, Map<ActionType, ActionTicker>> managers = new ConcurrentHashMap<>();

  private final NMSBridge bridge;

  private final FakeplayerConfig config;

  /** 每 tick 的动作执行预算; tick 源可替换, 供单元测试使用 */
  ActionTickBudget budget = new ActionTickBudget(Bukkit::getCurrentTick);

  @Inject
  public ActionManager(NMSBridge bridge, FakeplayerConfig config) {
    this.bridge = bridge;
    this.config = config;
    // tick 由各假人的 FakeplayerTicker 在实体调度器上按玩家驱动 (Folia 兼容), 见 #tick(Player)
  }

  public boolean hasActiveAction(@NotNull Player player, @NotNull ActionType action) {
    return Optional.ofNullable(this.managers.get(player.getUniqueId()))
        .map(manager -> manager.get(action))
        // -1 表示持续执行 (continuous) 的动作, 与 getActiveActions 的判定保持一致
        .filter(ac -> ac.getSetting().remains > 0 || ac.getSetting().remains == -1)
        .isPresent();
  }

  public @NotNull @Unmodifiable Set<ActionType> getActiveActions(@NotNull Player player) {
    var manager = this.managers.get(player.getUniqueId());
    if (manager == null || managers.isEmpty()) {
      return Collections.emptySet();
    }

    return manager.entrySet().stream()
        .filter(
            action -> {
              int remains = action.getValue().getSetting().remains;
              return remains > 0 || remains == -1;
            })
        .map(Map.Entry::getKey)
        .collect(Collectors.toSet());
  }

  /**
   * 复制当前活跃动作的配置, 供持久化 (如 restore-on-start) 使用。
   *
   * <p>返回的是副本, 快照线程无需担心与 tick 线程竞争。
   */
  public @NotNull Map<ActionType, ActionSetting> getSettings(@NotNull Player player) {
    var tickers = this.managers.get(player.getUniqueId());
    if (tickers == null || tickers.isEmpty()) {
      return Map.of();
    }

    var settings = new EnumMap<ActionType, ActionSetting>(ActionType.class);
    for (var entry : tickers.entrySet()) {
      var setting = entry.getValue().getSetting();
      if (setting.remains <= 0 && setting.remains != -1) {
        continue;
      }
      var copy =
          new ActionSetting(setting.maximum, setting.interval, setting.wait, setting.message);
      copy.remains = setting.remains;
      copy.targetX = setting.targetX;
      copy.targetY = setting.targetY;
      copy.targetZ = setting.targetZ;
      settings.put(entry.getKey(), copy);
    }
    return settings;
  }

  public void setAction(
      @NotNull Player player, @NotNull ActionType action, @NotNull ActionSetting setting) {
    var managers =
        this.managers.computeIfAbsent(player.getUniqueId(), key -> new ConcurrentHashMap<>());
    managers.put(action, bridge.createAction(player, action, setting));
  }

  /**
   * 立即执行一次动作, 不经过 ticker
   *
   * <p>同一 tick 内连续调用时, 走 ticker 会被后一次覆盖, 前一次永远不执行 (如连续 /fp say once 丢消息), 这里直接执行。
   *
   * <p>必须在假人所属的实体线程调用。
   */
  public void executeOnce(
      @NotNull Player player, @NotNull ActionType action, @NotNull ActionSetting setting) {
    var oneShot = setting.clone();
    oneShot.remains = 1;
    bridge.createAction(player, action, oneShot).tick();
  }

  public void stop(@NotNull Player player) {
    var managers = this.managers.get(player.getUniqueId());
    if (managers == null || managers.isEmpty()) {
      return;
    }

    for (var entry : managers.entrySet()) {
      // 原先把 ticker 直接和 ActionSetting 比 equals，类型不同恒 false，守卫一直没生效
      if (!entry.getValue().getSetting().equals(ActionSetting.stop())) {
        entry.setValue(bridge.createAction(player, entry.getKey(), ActionSetting.stop()));
      }
    }
  }

  /**
   * tick 指定假人的动作。
   *
   * <p>由 {@link io.github.hello09x.fakeplayer.core.entity.FakeplayerTicker} 在假人所属区域线程驱动 (Folia
   * 下不能跨区域线程操作实体)。
   */
  public void tick(@NotNull Player player) {
    var tickers = this.managers.get(player.getUniqueId());
    if (tickers == null || tickers.isEmpty()) {
      return;
    }

    if (!player.isValid()) {
      // 假人下线或者死亡
      this.managers.remove(player.getUniqueId());
      for (var ticker : tickers.values()) {
        ticker.stop();
      }
      return;
    }

    // 每 tick 动作执行预算: 大量 interval=1 的动作会占满主线程 (#122),
    // 超出预算的动作顺延到下一 tick; stop 不计预算, 保证动作能及时停下
    budget.setLimit(config.getActionPerTickLimit());
    var iterator = tickers.entrySet().iterator();
    while (iterator.hasNext()) {
      var ticker = iterator.next().getValue();
      if (!ticker.getSetting().equals(ActionSetting.stop()) && !budget.tryAcquire()) {
        continue;
      }
      try {
        if (ticker.tick()) {
          iterator.remove();
        }
      } catch (Throwable e) {
        log.warning(Throwables.getStackTraceAsString(e));
      }
    }
    if (tickers.isEmpty()) {
      this.managers.remove(player.getUniqueId());
    }
  }
}
