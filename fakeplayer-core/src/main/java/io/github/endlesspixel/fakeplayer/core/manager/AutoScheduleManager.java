package io.github.endlesspixel.fakeplayer.core.manager;

import com.google.inject.Inject;
import com.google.inject.Provider;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.autoschedule.AutoSchedulePlan;
import io.github.endlesspixel.fakeplayer.core.autoschedule.AutoSchedulePlanner;
import io.github.endlesspixel.fakeplayer.core.autoschedule.AutoScheduleProfile;
import io.github.endlesspixel.fakeplayer.core.http.HttpEventManager;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.entity.FakeplayerTicker;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.script.ScriptTriggerManager;
import io.github.hello09x.fakeplayer.core.util.OfflineCreator;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 按运营时段 / 在线人数 / TPS / 档位自动增减假人数量。
 *
 * <p>只管理由 {@link #AUTO_CREATOR_NAME} 创建的假人, 不触碰玩家手动召唤的假人; 实际目标数量还会受 {@code server-limit} 与 {@code
 * tps-adaptive} 降额封顶。
 */
@Singleton
public class AutoScheduleManager {

  public static final String AUTO_CREATOR_NAME = "AutoSchedule";
  private static final OfflineCreator AUTO_CREATOR = new OfflineCreator(AUTO_CREATOR_NAME);
  private static final Logger log = Main.getInstance().getLogger();

  private final FakeplayerConfig config;
  private final Provider<FakeplayerManager> managerProvider;
  private final TpsAdaptiveLimitManager tpsLimiter;
  private final Clock clock;
  private final @Nullable HttpEventManager events;
  private final @Nullable ScriptTriggerManager triggers;
  private final AtomicInteger pendingSpawns = new AtomicInteger();
  private final Object taskLock = new Object();
  private final Object scheduleEventLock = new Object();

  private volatile @Nullable String sceneOverride;
  private @Nullable String lastPublishedSetting;
  private @Nullable String lastPublishedScene;
  private volatile @Nullable List<String> cachedAvailableScenes;
  private volatile @Nullable Map<String, ?> cachedScenesSource;
  private @Nullable TaskHandle task;

  public AutoScheduleManager(
      FakeplayerConfig config,
      Provider<FakeplayerManager> managerProvider,
      TpsAdaptiveLimitManager tpsLimiter) {
    this(config, managerProvider, tpsLimiter, Clock.systemDefaultZone(), null, null);
  }

  AutoScheduleManager(
      FakeplayerConfig config,
      Provider<FakeplayerManager> managerProvider,
      TpsAdaptiveLimitManager tpsLimiter,
      Clock clock) {
    this(config, managerProvider, tpsLimiter, clock, null, null);
  }

  AutoScheduleManager(
      FakeplayerConfig config,
      Provider<FakeplayerManager> managerProvider,
      TpsAdaptiveLimitManager tpsLimiter,
      Clock clock,
      @Nullable HttpEventManager events) {
    this(config, managerProvider, tpsLimiter, clock, events, null);
  }

  @Inject
  public AutoScheduleManager(
      FakeplayerConfig config,
      Provider<FakeplayerManager> managerProvider,
      TpsAdaptiveLimitManager tpsLimiter,
      HttpEventManager events,
      @Nullable ScriptTriggerManager triggers) {
    this(config, managerProvider, tpsLimiter, Clock.systemDefaultZone(), events, triggers);
  }

  AutoScheduleManager(
      FakeplayerConfig config,
      Provider<FakeplayerManager> managerProvider,
      TpsAdaptiveLimitManager tpsLimiter,
      Clock clock,
      @Nullable HttpEventManager events,
      @Nullable ScriptTriggerManager triggers) {
    this.config = config;
    this.managerProvider = managerProvider;
    this.tpsLimiter = tpsLimiter;
    this.clock = clock;
    this.events = events;
    this.triggers = triggers;
  }

  public void start() {
    synchronized (taskLock) {
      this.reschedule();
    }
  }

  public void reload() {
    synchronized (taskLock) {
      this.sceneOverride = null;
      this.cachedAvailableScenes = null;
      this.cachedScenesSource = null;
      synchronized (scheduleEventLock) {
        this.lastPublishedSetting = null;
        this.lastPublishedScene = null;
      }
      this.reschedule();
    }
  }

  public void shutdown() {
    synchronized (taskLock) {
      if (this.task != null) {
        this.task.cancel();
        this.task = null;
      }
    }
  }

  private void reschedule() {
    if (this.task != null) {
      this.task.cancel();
      this.task = null;
    }
    if (!this.config.isAutoScheduleEnabled()) {
      return;
    }
    var intervalTicks = Math.max(1L, this.config.getAutoScheduleInterval()) * 20L;
    this.task =
        Schedulers.globalTimer(
            Main.getInstance(), intervalTicks, intervalTicks, this::reconcileSafely);
  }

  /** 当前生效的场景设置: 临时切换优先, 否则读取配置 (auto 或场景名)。 */
  public @NotNull String currentSceneSetting() {
    var override = this.sceneOverride;
    if (override != null) {
      return override;
    }
    var configured = AutoSchedulePlanner.normalize(this.config.getAutoScheduleScene());
    return configured.isEmpty() ? AutoSchedulePlanner.AUTO : configured;
  }

  public @NotNull List<String> availableScenes() {
    var source = this.config.getAutoScheduleScenes();
    var cached = this.cachedAvailableScenes;
    if (cached != null && this.cachedScenesSource == source) {
      return cached;
    }
    var names = new ArrayList<String>(source.size() + 1);
    names.add(AutoSchedulePlanner.AUTO);
    names.addAll(source.keySet());
    var copy = List.copyOf(names);
    this.cachedScenesSource = source;
    this.cachedAvailableScenes = copy;
    return copy;
  }

  /**
   * 临时切换场景, 仅保存在内存中, 不写入 config.yml; /fp reload 后恢复配置文件中的 scene。
   *
   * @return 场景不存在时返回 false
   */
  public boolean setScene(@NotNull String scene) {
    var normalized = AutoSchedulePlanner.normalize(scene);
    if (normalized.isEmpty()) {
      return false;
    }
    if (!normalized.equals(AutoSchedulePlanner.AUTO)
        && !this.config.getAutoScheduleScenes().containsKey(normalized)) {
      return false;
    }
    this.sceneOverride = normalized;
    this.trigger();
    return true;
  }

  /** 立即触发一次调度; 自动调度未启用时返回 false。 */
  public boolean trigger() {
    if (!this.config.isAutoScheduleEnabled()) {
      return false;
    }
    Schedulers.global(Main.getInstance(), this::reconcileSafely);
    return true;
  }

  public @NotNull ScheduleStatus status() {
    var manager = this.managerProvider.get();
    var autoFakes = manager.getAll(AUTO_CREATOR);
    var now = LocalDateTime.now(this.clock);
    var tps = this.currentTps();
    var online = this.countRealPlayers(manager);
    var setting = this.currentSceneSetting();
    var plan =
        this.config
            .getAutoSchedulePlanner()
            .resolve(setting, now.toLocalTime(), now.getDayOfWeek(), online, tps);
    var serverLimit = this.config.getServerLimit();
    var otherFakes = Math.max(0, manager.getSize() - autoFakes.size());
    var availableSlots = Math.max(0, serverLimit - otherFakes);
    var target = this.computeTarget(plan, online, availableSlots);
    return new ScheduleStatus(
        this.config.isAutoScheduleEnabled(),
        this.config.getAutoScheduleInterval(),
        this.config.getAutoScheduleBatchSize(),
        setting,
        plan.scene(),
        plan.profile() == null ? null : plan.profile().name(),
        online,
        tps,
        autoFakes.size(),
        target,
        this.tpsLimiter.getReduction(),
        availableSlots,
        this.availableScenes());
  }

  private void reconcileSafely() {
    try {
      this.reconcile();
    } catch (Throwable e) {
      log.log(Level.WARNING, "Automatic fake-player schedule reconciliation failed", e);
    }
  }

  private void reconcile() {
    if (!this.config.isAutoScheduleEnabled()) {
      return;
    }
    var manager = this.managerProvider.get();
    var autoFakes = manager.getAll(AUTO_CREATOR);
    var pending = this.pendingSpawns.get();
    var scheduled = autoFakes.size() + pending;
    var now = LocalDateTime.now(this.clock);
    var tps = this.currentTps();
    var online = this.countRealPlayers(manager);
    var setting = this.currentSceneSetting();
    var plan =
        this.config
            .getAutoSchedulePlanner()
            .resolve(setting, now.toLocalTime(), now.getDayOfWeek(), online, tps);
    this.publishScheduleChangeIfNeeded(setting, plan, online, tps);
    var otherFakes = Math.max(0, manager.getSize() - autoFakes.size());
    var availableSlots = Math.max(0, this.config.getServerLimit() - otherFakes);
    var target = this.computeTarget(plan, online, availableSlots);
    var batch = this.config.getAutoScheduleBatchSize();

    if (scheduled < target) {
      var count = target - scheduled;
      if (batch > 0) {
        count = Math.min(count, batch);
      }
      this.spawn(manager, count);
    } else if (scheduled > target && pending == 0) {
      var count = scheduled - target;
      if (batch > 0) {
        count = Math.min(count, batch);
      }
      this.remove(manager, autoFakes, count);
    }
  }

  private void publishScheduleChangeIfNeeded(
      @NotNull String setting, @NotNull AutoSchedulePlan plan, int onlinePlayers, double tps) {
    if (this.events == null && this.triggers == null) {
      return;
    }
    synchronized (scheduleEventLock) {
      if (Objects.equals(this.lastPublishedSetting, setting)
          && Objects.equals(this.lastPublishedScene, plan.scene())) {
        return;
      }
      this.lastPublishedSetting = setting;
      this.lastPublishedScene = plan.scene();
    }
    var profile = plan.profile();
    if (this.events != null) {
      this.events.publishSchedule(
          setting, plan.scene(), profile == null ? null : profile.name(), onlinePlayers, tps);
    }
    if (this.triggers != null) {
      this.triggers.onScheduleChange(
          setting, plan.scene(), profile == null ? null : profile.name(), onlinePlayers, tps);
    }
  }

  private int computeTarget(@NotNull AutoSchedulePlan plan, int onlinePlayers, int availableSlots) {
    AutoScheduleProfile profile = plan.profile();
    if (profile == null) {
      return 0;
    }
    // TPS 降额仍作为自动调度的上限, 但不把目标抬高到 min-count 以上
    var reduction = this.config.isTpsAdaptiveEnabled() ? this.tpsLimiter.getReduction() : 0;
    return AutoSchedulePlanner.applyCaps(
        profile.target(onlinePlayers),
        availableSlots,
        reduction,
        this.config.getTpsAdaptiveMinCount());
  }

  private int countRealPlayers(@NotNull FakeplayerManager manager) {
    var count = 0;
    for (Player player : Bukkit.getOnlinePlayers()) {
      if (manager.isNotFake(player)) {
        count++;
      }
    }
    return count;
  }

  private double currentTps() {
    var tps = Bukkit.getServer().getTPS();
    return tps == null || tps.length == 0 || !Double.isFinite(tps[0]) ? 20D : tps[0];
  }

  private void spawn(@NotNull FakeplayerManager manager, int count) {
    if (count <= 0) {
      return;
    }
    var worlds = Bukkit.getWorlds();
    if (worlds.isEmpty()) {
      log.warning("Cannot run automatic fake-player schedule: no worlds are loaded");
      return;
    }
    var location = worlds.get(0).getSpawnLocation().clone();
    for (var i = 0; i < count; i++) {
      this.pendingSpawns.incrementAndGet();
      CompletableFuture<Player> future;
      try {
        future = manager.spawnAsync(AUTO_CREATOR, null, location, FakeplayerTicker.NON_REMOVE_AT);
      } catch (RuntimeException e) {
        this.pendingSpawns.decrementAndGet();
        log.log(Level.WARNING, "Failed to schedule an automatic fake player", e);
        break;
      }
      future.whenComplete(
          (player, error) -> {
            this.pendingSpawns.decrementAndGet();
            if (error != null) {
              log.log(Level.WARNING, "Failed to spawn an automatic fake player", error);
            }
          });
    }
  }

  private void remove(
      @NotNull FakeplayerManager manager, @NotNull List<Player> autoFakes, int count) {
    var removed = 0;
    for (var i = autoFakes.size() - 1; i >= 0 && removed < count; i--) {
      var fake = autoFakes.get(i);
      if (fake == null) {
        continue;
      }
      if (manager.remove(fake.getName(), "Auto schedule: target decreased")) {
        removed++;
      }
    }
  }

  public record ScheduleStatus(
      boolean enabled,
      int intervalSeconds,
      int batchSize,
      @NotNull String sceneSetting,
      @NotNull String resolvedScene,
      @Nullable String profile,
      int onlineRealPlayers,
      double tps,
      int scheduled,
      int target,
      int tpsReduction,
      int availableServerSlots,
      @NotNull List<String> scenes) {}
}
