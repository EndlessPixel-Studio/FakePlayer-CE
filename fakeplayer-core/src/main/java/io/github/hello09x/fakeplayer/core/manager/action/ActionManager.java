package io.github.hello09x.fakeplayer.core.manager.action;

import com.google.common.base.Throwables;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.http.HttpEventManager;
import io.github.hello09x.fakeplayer.api.action.ActionRegistry;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionTicker;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.api.spi.SimpleActionTicker;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.entity.action.impl.FollowAction;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

@Singleton
public class ActionManager {

  private static final Logger log = Main.getInstance().getLogger();

  private final Map<UUID, Map<ActionType, ActionTicker>> managers = new ConcurrentHashMap<>();

  /** 第三方通过 {@link ActionRegistry} 注册的动作，与内置动作分开存放，避免改动 PAPI/HTTP 的旧契约。 */
  private final Map<UUID, Map<String, ActionTicker>> customManagers = new ConcurrentHashMap<>();

  private final NMSBridge bridge;

  private final ActionRegistry registry;

  private final FakeplayerConfig config;

  private final @Nullable HttpEventManager events;

  /** 每 tick 的动作执行预算; tick 源可替换, 供单元测试使用 */
  ActionTickBudget budget = new ActionTickBudget(Bukkit::getCurrentTick);

  public ActionManager(NMSBridge bridge, ActionRegistry registry, FakeplayerConfig config) {
    this(bridge, registry, config, null);
  }

  @Inject
  public ActionManager(
      NMSBridge bridge, ActionRegistry registry, FakeplayerConfig config, HttpEventManager events) {
    this.bridge = bridge;
    this.registry = registry;
    this.config = config;
    this.events = events;
    for (var type : ActionType.values()) {
      registry.register(
          type.name(),
          type.translationKey(),
          (fake, setting, nms) -> nms.createAction(fake, type, setting));
    }
    registry.register(
        "follow",
        "fakeplayer.action.follow",
        (fake, setting, nms) ->
            new SimpleActionTicker(
                nms, new FollowAction(nms.fromPlayer(fake), fake, setting), setting));
    // tick 由各假人的 FakeplayerTicker 在实体调度器上按玩家驱动 (Folia 兼容), 见 #tick(Player)
  }

  private static boolean isActive(@NotNull ActionSetting setting) {
    // -1 表示持续执行 (continuous) 的动作, 与 getActiveActions 的判定保持一致
    return setting.remains > 0 || setting.remains == -1;
  }

  /** 当前所有假人活跃动作条目数（内置 + 自定义），供 /metrics 抓取。 */
  public int activeActionCount() {
    int count = 0;
    for (var tickers : this.managers.values()) {
      for (var ticker : tickers.values()) {
        var setting = ticker.getSetting();
        if (setting != null && isActive(setting)) {
          count++;
        }
      }
    }
    for (var tickers : this.customManagers.values()) {
      for (var ticker : tickers.values()) {
        var setting = ticker.getSetting();
        if (setting != null && isActive(setting)) {
          count++;
        }
      }
    }
    return count;
  }

  public int tickBudgetUsed() {
    return this.budget.used();
  }

  public int tickBudgetLimit() {
    return this.budget.limit();
  }

  public long tickBudgetDeferredTotal() {
    return this.budget.deferredTotal();
  }

  public boolean hasActiveAction(@NotNull Player player, @NotNull ActionType action) {
    var manager = this.managers.get(player.getUniqueId());
    if (manager == null) {
      return false;
    }
    var ticker = manager.get(action);
    return ticker != null && isActive(ticker.getSetting());
  }

  public @NotNull @Unmodifiable Set<ActionType> getActiveActions(@NotNull Player player) {
    var manager = this.managers.get(player.getUniqueId());
    if (manager == null || manager.isEmpty()) {
      return Collections.emptySet();
    }

    Set<ActionType> active = null;
    for (var entry : manager.entrySet()) {
      if (isActive(entry.getValue().getSetting())) {
        if (active == null) {
          active = EnumSet.noneOf(ActionType.class);
        }
        active.add(entry.getKey());
      }
    }
    return active == null ? Collections.emptySet() : Collections.unmodifiableSet(active);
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
      copy.gotoAllowTeleport = setting.gotoAllowTeleport;
      copy.gotoAllowDig = setting.gotoAllowDig;
      copy.gotoAllowUnreachableDig = setting.gotoAllowUnreachableDig;
      settings.put(entry.getKey(), copy);
    }
    return settings;
  }

  public void setAction(
      @NotNull Player player, @NotNull ActionType action, @NotNull ActionSetting setting) {
    var managers =
        this.managers.computeIfAbsent(player.getUniqueId(), key -> new ConcurrentHashMap<>());
    this.stopTicker(player, action.name(), managers.get(action));
    managers.put(action, bridge.createAction(player, action, setting));
    if (isActive(setting)) {
      this.emitAction(player, action.name(), "started");
    }
  }

  /** 按名称设置动作，内置与第三方注册的动作都可用。 */
  public void setAction(
      @NotNull Player player, @NotNull String actionName, @NotNull ActionSetting setting) {
    var builtIn = this.builtIn(actionName);
    if (builtIn != null) {
      this.setAction(player, builtIn, setting);
      return;
    }
    var tickers =
        this.customManagers.computeIfAbsent(player.getUniqueId(), key -> new ConcurrentHashMap<>());
    var actionKey = key(actionName);
    this.stopTicker(player, actionKey, tickers.get(actionKey));
    tickers.put(actionKey, this.createCustom(player, actionName, setting));
    if (isActive(setting)) {
      this.emitAction(player, actionKey, "started");
    }
  }

  /**
   * @return 当前所有活跃动作的名称（内置 + 自定义）
   */
  public @NotNull @Unmodifiable Set<String> getActiveActionNames(@NotNull Player player) {
    var id = player.getUniqueId();
    Set<String> names = null;
    var tickers = this.managers.get(id);
    if (tickers != null) {
      for (var entry : tickers.entrySet()) {
        if (isActive(entry.getValue().getSetting())) {
          if (names == null) {
            names = new HashSet<>();
          }
          names.add(entry.getKey().name());
        }
      }
    }
    var custom = this.customManagers.get(id);
    if (custom != null) {
      for (var entry : custom.entrySet()) {
        if (isActive(entry.getValue().getSetting())) {
          if (names == null) {
            names = new HashSet<>();
          }
          names.add(entry.getKey());
        }
      }
    }
    return names == null ? Collections.emptySet() : Collections.unmodifiableSet(names);
  }

  public boolean hasActiveAction(@NotNull Player player, @NotNull String actionName) {
    var builtIn = this.builtIn(actionName);
    if (builtIn != null) {
      return this.hasActiveAction(player, builtIn);
    }
    var ticker = this.custom(player, key(actionName));
    return ticker != null && isActive(ticker.getSetting());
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
    var ticker = bridge.createAction(player, action, oneShot);
    this.executeOnce(player, action.name(), ticker, setting.maximum != 0);
  }

  /** 按名称立即执行一次动作，内置与第三方注册的动作都可用。 */
  public void executeOnce(
      @NotNull Player player, @NotNull String actionName, @NotNull ActionSetting setting) {
    var builtIn = this.builtIn(actionName);
    if (builtIn != null) {
      this.executeOnce(player, builtIn, setting);
      return;
    }
    var oneShot = setting.clone();
    oneShot.remains = 1;
    var ticker = this.createCustom(player, actionName, oneShot);
    this.executeOnce(player, key(actionName), ticker, setting.maximum != 0);
  }

  private void executeOnce(
      @NotNull Player player,
      @NotNull String actionName,
      @NotNull ActionTicker ticker,
      boolean track) {
    if (track) {
      this.emitAction(player, actionName, "started");
    }
    try {
      ticker.tick();
      if (track) {
        this.emitAction(player, actionName, "finished");
      }
    } catch (RuntimeException | Error e) {
      if (track) {
        this.emitAction(player, actionName, "stopped");
      }
      throw e;
    }
  }

  private @Nullable ActionType builtIn(@NotNull String name) {
    try {
      return ActionType.valueOf(name.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private @NotNull ActionTicker createCustom(
      @NotNull Player player, @NotNull String name, @NotNull ActionSetting setting) {
    var factory = this.registry.get(name);
    if (factory == null) {
      throw new IllegalArgumentException("Unknown action: " + name);
    }
    return factory.create(player, setting, this.bridge);
  }

  private static @NotNull String key(@NotNull String name) {
    return name.trim().toLowerCase(Locale.ROOT).replace('-', '_');
  }

  private @Nullable ActionTicker custom(@NotNull Player player, @NotNull String key) {
    var tickers = this.customManagers.get(player.getUniqueId());
    return tickers == null ? null : tickers.get(key);
  }

  public void stop(@NotNull Player player) {
    var id = player.getUniqueId();
    var managers = this.managers.get(id);
    if (managers != null) {
      for (var entry : managers.entrySet()) {
        this.stopTicker(player, entry.getKey().name(), entry.getValue());
      }
      managers.clear();
      if (managers.isEmpty()) {
        this.managers.remove(id, managers);
      }
    }

    var custom = this.customManagers.get(id);
    if (custom != null) {
      for (var entry : custom.entrySet()) {
        this.stopTicker(player, entry.getKey(), entry.getValue());
      }
      custom.clear();
      if (custom.isEmpty()) {
        this.customManagers.remove(id, custom);
      }
    }
  }

  /** 替换/停止动作前先让旧动作收尾, 避免 GotoAction 等设置的临时状态残留 */
  private void stopTicker(
      @Nullable Player player, @NotNull String actionName, @Nullable ActionTicker ticker) {
    if (ticker == null || ticker.getSetting().isStop()) {
      return;
    }
    try {
      ticker.stop();
    } catch (Throwable e) {
      log.warning(Throwables.getStackTraceAsString(e));
    } finally {
      if (player != null) {
        this.emitEnded(player, actionName, ticker, "stopped");
      }
    }
  }

  private void emitEnded(
      @NotNull Player player,
      @NotNull String actionName,
      @NotNull ActionTicker ticker,
      @NotNull String state) {
    var setting = ticker.getSetting();
    if (setting == null || setting.maximum == 0) {
      return;
    }
    this.emitAction(player, actionName, state);
  }

  private void emitAction(
      @NotNull Player player, @NotNull String actionName, @NotNull String state) {
    if (this.events != null) {
      this.events.publishAction(player, actionName, state);
    }
  }

  /**
   * tick 指定假人的动作。
   *
   * <p>由 {@link io.github.hello09x.fakeplayer.core.entity.FakeplayerTicker} 在假人所属区域线程驱动 (Folia
   * 下不能跨区域线程操作实体)。
   */
  public void tick(@NotNull Player player) {
    var id = player.getUniqueId();
    var tickers = this.managers.get(id);
    var custom = this.customManagers.get(id);
    if ((tickers == null || tickers.isEmpty()) && (custom == null || custom.isEmpty())) {
      return;
    }

    if (!player.isValid()) {
      // 假人下线或者死亡
      this.stopAll(player, id, tickers, custom);
      return;
    }

    // 每 tick 动作执行预算: 大量 interval=1 的动作会占满主线程 (#122),
    // 超出预算的动作顺延到下一 tick; stop 不计预算, 保证动作能及时停下
    budget.setLimit(config.getActionPerTickLimit());
    if (tickers != null) {
      this.tickMap(player, tickers);
    }
    if (custom != null) {
      this.tickMap(player, custom);
    }
    if (tickers != null && tickers.isEmpty()) {
      this.managers.remove(id, tickers);
    }
    if (custom != null && custom.isEmpty()) {
      this.customManagers.remove(id, custom);
    }
  }

  private void stopAll(
      @NotNull Player player,
      @NotNull UUID id,
      @Nullable Map<ActionType, ActionTicker> tickers,
      @Nullable Map<String, ActionTicker> custom) {
    this.managers.remove(id);
    this.customManagers.remove(id);
    if (tickers != null) {
      for (var entry : tickers.entrySet()) {
        this.stopTicker(player, entry.getKey().name(), entry.getValue());
      }
    }
    if (custom != null) {
      for (var entry : custom.entrySet()) {
        this.stopTicker(player, entry.getKey(), entry.getValue());
      }
    }
  }

  private void tickMap(@NotNull Player player, @NotNull Map<?, ActionTicker> tickers) {
    var iterator = tickers.entrySet().iterator();
    while (iterator.hasNext()) {
      var entry = iterator.next();
      var ticker = entry.getValue();
      var actionName =
          entry.getKey() instanceof ActionType type ? type.name() : String.valueOf(entry.getKey());
      if (!ticker.getSetting().isStop() && !budget.tryAcquire()) {
        continue;
      }
      try {
        if (ticker.tick()) {
          this.emitEnded(player, actionName, ticker, "finished");
          iterator.remove();
        }
      } catch (Throwable e) {
        // 持续抛异常的动作若留在表里会每 tick 重试并刷整段堆栈, 停掉并移除避免日志洪泛
        log.warning(Throwables.getStackTraceAsString(e));
        iterator.remove();
        this.stopTicker(player, actionName, ticker);
      }
    }
  }
}
