package io.github.hello09x.fakeplayer.core.manager;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.entity.FakeplayerTicker;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.repository.model.Feature;
import io.github.hello09x.fakeplayer.core.util.Attributes;
import io.github.hello09x.fakeplayer.core.util.OfflineCreator;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 记录当前在线的假人, 并在服务器下次启动时自动恢复。
 *
 * <p>开启 {@code restore-on-start} 后:
 *
 * <ul>
 *   <li>周期性把在线假人 (名称 / 创建者 / 位置 / 特性 / 进行中的动作) 写入快照文件, 关服前再写一次
 *   <li>服务器启动完成的 {@link ServerLoadEvent} 后, 按快照逐个异步重建假人
 * </ul>
 */
@Singleton
public class FakeplayerRestoreManager implements Listener {

  private static final Logger log = Main.getInstance().getLogger();

  private static final String FILE_NAME = "restore-fakeplayers.txt";
  private static final String SEPARATOR = "|";
  private static final long SNAPSHOT_INTERVAL_TICKS = 20L * 30;

  private final FakeplayerManager manager;
  private final FakeplayerConfig config;
  private final ActionManager actionManager;

  private volatile String lastSnapshot;

  /** 快照写盘线程: 采集仍在主线程, 文件 IO 放到后台, 不阻塞 tick */
  private final ExecutorService writer =
      Executors.newSingleThreadExecutor(
          runnable -> {
            var thread = new Thread(runnable, "fakeplayer-restore-writer");
            thread.setDaemon(true);
            return thread;
          });

  private final Object writeLock = new Object();

  /** 等待写出的最新快照 (写合并), 由 {@link #writeLock} 保护 */
  private String pendingContent;

  /** 是否已有后台写任务, 由 {@link #writeLock} 保护 */
  private boolean writing;

  /** 关服后不再接受异步快照 */
  private boolean closed;

  @Inject
  public FakeplayerRestoreManager(
      FakeplayerManager manager, FakeplayerConfig config, ActionManager actionManager) {
    this.manager = manager;
    this.config = config;
    this.actionManager = actionManager;
  }

  /**
   * 注册周期性快照任务 (插件启用时调用)
   *
   * <p>任务始终注册, 是否记录由 {@link #saveSnapshot()} 内的配置开关决定, 以便 /fp reload 后动态生效。
   */
  public void start() {
    Schedulers.asyncTimer(
        Main.getInstance(),
        SNAPSHOT_INTERVAL_TICKS,
        SNAPSHOT_INTERVAL_TICKS,
        // 定时器只是闹钟: 采集要读假人的位置、动作与特性, 这些都在主线程上, 不能在异步线程直接读
        () -> Schedulers.global(Main.getInstance(), this::saveSnapshot));
  }

  /** 将当前在线假人 (名称 / 创建者 / 位置 / 特性 / 进行中的动作) 写入快照文件 */
  public synchronized void saveSnapshot() {
    var content = this.collectSnapshot();
    if (content == null || content.equals(this.lastSnapshot)) {
      return;
    }
    // 内容没变就不落盘, 避免每 30 秒无谓写文件; lastSnapshot 只在写盘成功后更新
    this.enqueueWrite(content);
  }

  /** 关服时同步落盘: 等后台把已排队的快照写完, 再把最新快照写入, 保证文件是最后一刻的状态 */
  public synchronized void saveSnapshotNow() {
    var content = this.collectSnapshot();
    synchronized (this.writeLock) {
      this.closed = true;
      // 丢弃还没写出的合并内容, 直接以这次的最新快照为准
      this.pendingContent = null;
    }
    try {
      if (content != null) {
        // 单线程执行器 FIFO: 该任务排在所有已提交的写之后, 保证最新快照最后落盘
        this.writer.submit(() -> this.writeContent(content)).get(5, TimeUnit.SECONDS);
      }
    } catch (Exception e) {
      if (e instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      if (content != null) {
        this.writeContent(content);
      }
    } finally {
      this.writer.shutdown();
    }
  }

  /** 采集当前在线假人快照; 未开启 restore-on-start 时返回 null */
  private @Nullable String collectSnapshot() {
    if (!config.isRestoreOnStart()) {
      return null;
    }
    var lines = new ArrayList<String>();
    for (var player : manager.getAll()) {
      var creator = manager.getCreatorName(player);
      if (creator == null) {
        continue;
      }
      var location = player.getLocation();
      lines.add(
          String.join(
              SEPARATOR,
              player.getName(),
              creator,
              location.getWorld().getName(),
              String.valueOf(location.getX()),
              String.valueOf(location.getY()),
              String.valueOf(location.getZ()),
              String.valueOf(location.getYaw()),
              String.valueOf(location.getPitch()),
              this.encodeActions(actionManager.getSettings(player)),
              this.encodeFeatures(player)));
    }
    return String.join("\n", lines);
  }

  /** 把快照交给后台写线程; 写线程忙时只保留最新一份, 合并连续写入 */
  private void enqueueWrite(@NotNull String content) {
    synchronized (this.writeLock) {
      if (this.closed) {
        return;
      }
      this.pendingContent = content;
      if (this.writing) {
        return;
      }
      this.writing = true;
    }
    this.writer.execute(this::drainWrites);
  }

  private void drainWrites() {
    while (true) {
      String content;
      synchronized (this.writeLock) {
        content = this.pendingContent;
        this.pendingContent = null;
        if (content == null) {
          this.writing = false;
          return;
        }
      }
      this.writeContent(content);
    }
  }

  /**
   * 假人离场 (例如被 {@code /fp remove} 移除) 后立即重写快照。
   *
   * <p>否则在下次定时快照之前服务器异常关闭, 已经移除的假人会被重新恢复。
   */
  @EventHandler(priority = EventPriority.MONITOR)
  public void onQuit(@NotNull PlayerQuitEvent event) {
    // 关服时假人也会逐个离场, 此时由 onDisable 统一写一次, 否则快照会被写成空
    if (Bukkit.isStopping() || !Main.getInstance().isEnabled()) {
      return;
    }
    if (manager.isNotFake(event.getPlayer())) {
      return;
    }
    this.saveSnapshot();
  }

  /** 服务器启动完成后, 按快照自动恢复假人 */
  @EventHandler(priority = EventPriority.MONITOR)
  public void onServerLoad(@NotNull ServerLoadEvent event) {
    if (event.getType() != ServerLoadEvent.LoadType.STARTUP) {
      return;
    }
    if (!config.isRestoreOnStart()) {
      return;
    }
    var entries = this.read();
    if (entries.isEmpty()) {
      return;
    }

    log.info("Restoring %d fake player(s) from the last session...".formatted(entries.size()));
    var lifespan =
        Optional.ofNullable(config.getLifespan())
            .map(Duration::toMillis)
            .orElse(FakeplayerTicker.NON_REMOVE_AT);

    // 逐个重建需要等待, 放到异步线程串行执行 (与 /spawn 的异步生成流程一致)
    Schedulers.async(
        Main.getInstance(),
        () -> {
          var restored = 0;
          for (var entry : entries) {
            try {
              var location = this.resolveLocation(entry);
              var restore =
                  manager.spawnAsync(
                      new OfflineCreator(entry.creator()), entry.name(), location, lifespan);
              Player player;
              try {
                player = restore.get(30, TimeUnit.SECONDS);
              } catch (TimeoutException | InterruptedException error) {
                restore.cancel(false);
                throw error;
              }
              if (player != null) {
                restored++;
                this.restoreState(player, entry.features(), entry.actions());
                log.info(
                    "Restored fake player %s (creator: %s)"
                        .formatted(entry.name(), entry.creator()));
              }
            } catch (InterruptedException error) {
              Thread.currentThread().interrupt();
              return;
            } catch (Exception e) {
              log.warning(
                  "Failed to restore fake player %s: %s".formatted(entry.name(), e.getMessage()));
            }
            try {
              Thread.sleep(1000L);
            } catch (InterruptedException ignored) {
              Thread.currentThread().interrupt();
              return;
            }
          }
          log.info(
              "Restore finished: %d/%d fake player(s) restored"
                  .formatted(restored, entries.size()));
        });
  }

  private @NotNull Location resolveLocation(@NotNull Entry entry) {
    var world = Bukkit.getWorld(entry.world());
    if (world == null) {
      log.warning(
          "Skipping restore for fake player %s because saved world %s is not loaded or unavailable"
              .formatted(entry.name(), entry.world()));
      throw new IllegalStateException("Saved world is unavailable: " + entry.world());
    }
    return new Location(world, entry.x(), entry.y(), entry.z(), entry.yaw(), entry.pitch());
  }

  private void writeContent(@NotNull String content) {
    try {
      var folder = Main.getInstance().getDataFolder();
      if (!folder.exists() && !folder.mkdirs()) {
        return;
      }
      var target = folder.toPath().resolve(FILE_NAME);
      // A unique temp file avoids two concurrent writes (background writer + shutdown fallback)
      // clobbering each other's temporary file.
      var tmp = Files.createTempFile(folder.toPath(), FILE_NAME + "-", ".tmp");
      try {
        Files.writeString(tmp, content, StandardCharsets.UTF_8);
        try {
          Files.move(
              tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
          Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
      } finally {
        Files.deleteIfExists(tmp);
      }
      this.lastSnapshot = content;
    } catch (IOException e) {
      log.warning("Failed to save fake player restore list: " + e);
    }
  }

  private @NotNull List<Entry> read() {
    var file = Main.getInstance().getDataFolder().toPath().resolve(FILE_NAME);
    if (!Files.isRegularFile(file)) {
      return List.of();
    }
    try {
      var entries = new ArrayList<Entry>();
      for (var line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        var entry = this.parse(line);
        if (entry != null) {
          entries.add(entry);
        }
      }
      return entries;
    } catch (IOException e) {
      log.warning("Failed to read fake player restore list: " + e);
      return List.of();
    }
  }

  private @Nullable Entry parse(@NotNull String line) {
    var parts = line.trim().split("\\" + SEPARATOR);
    if (parts.length < 8 || parts[0].isBlank() || parts[1].isBlank()) {
      return null;
    }
    try {
      return new Entry(
          parts[0],
          parts[1],
          parts[2],
          Double.parseDouble(parts[3]),
          Double.parseDouble(parts[4]),
          Double.parseDouble(parts[5]),
          Float.parseFloat(parts[6]),
          Float.parseFloat(parts[7]),
          parts.length > 9 ? this.decodeFeatures(parts[9]) : List.of(),
          parts.length > 8 ? this.decodeActions(parts[8]) : List.of());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  /**
   * 恢复假人上次的特性与动作; 必须在假人所属的实体线程执行
   *
   * <p>先特性后动作: {@code look_at_entity} 同时属于两者, 以动作快照为准
   */
  private void restoreState(
      @NotNull Player player,
      @NotNull List<FeatureEntry> features,
      @NotNull List<ActionEntry> actions) {
    Schedulers.entity(
        Main.getInstance(),
        player,
        () -> {
          if (!player.isValid()) {
            return;
          }
          // 即使快照里没有特性/动作，也要校验坏档里的移动速度
          Attributes.sanitizeMovementSpeed(player, log);
          if (features.isEmpty() && actions.isEmpty()) {
            return;
          }
          for (var entry : features) {
            var modifier = entry.feature().getModifier();
            if (modifier == null) {
              continue;
            }
            try {
              modifier.accept(player, entry.value());
            } catch (RuntimeException e) {
              log.warning(
                  "Failed to restore feature %s of %s: %s"
                      .formatted(entry.feature(), player.getName(), e.getMessage()));
            }
          }
          for (var action : actions) {
            try {
              actionManager.setAction(player, action.type(), action.setting());
            } catch (RuntimeException e) {
              log.warning(
                  "Failed to restore action %s of %s: %s"
                      .formatted(action.type(), player.getName(), e.getMessage()));
            }
          }
        });
  }

  /**
   * 编码为 {@code FEATURE=value;FEATURE=value}
   *
   * <p>只记录既能读出又能回放的项: {@code skin} 在生成时已确定, 没有读写函数, 故跳过。
   */
  private @NotNull String encodeFeatures(@NotNull Player player) {
    var encoded = new StringBuilder();
    for (var feature : Feature.values()) {
      var detector = feature.getDetector();
      if (detector == null || feature.getModifier() == null) {
        continue;
      }
      String value;
      try {
        value = detector.apply(player);
      } catch (RuntimeException e) {
        continue;
      }
      if (value == null || value.isBlank()) {
        continue;
      }
      if (!encoded.isEmpty()) {
        encoded.append(';');
      }
      encoded.append(feature.name()).append('=').append(value);
    }
    return encoded.toString();
  }

  private @NotNull List<FeatureEntry> decodeFeatures(@NotNull String encoded) {
    if (encoded.isBlank()) {
      return List.of();
    }
    var features = new ArrayList<FeatureEntry>();
    for (var part : encoded.split(";")) {
      var index = part.indexOf('=');
      if (index <= 0) {
        continue;
      }
      try {
        features.add(
            new FeatureEntry(Feature.valueOf(part.substring(0, index)), part.substring(index + 1)));
      } catch (IllegalArgumentException e) {
        log.warning("Failed to decode restored feature: " + part);
      }
    }
    return features;
  }

  /**
   * 编码为 {@code
   * TYPE,maximum,remains,interval,wait,message,tx,ty,tz,allowTeleport,allowDig,allowUnreachableDig},
   * 多个动作以 {@code ;} 分隔。
   *
   * <p>只有 message 是自由文本, 用 Base64 避免与分隔符冲突。
   */
  private @NotNull String encodeActions(@NotNull Map<ActionType, ActionSetting> settings) {
    if (settings.isEmpty()) {
      return "";
    }
    var encoded = new StringBuilder();
    for (var entry : settings.entrySet()) {
      var setting = entry.getValue();
      if (!encoded.isEmpty()) {
        encoded.append(';');
      }
      encoded
          .append(entry.getKey().name())
          .append(',')
          .append(setting.maximum)
          .append(',')
          .append(setting.remains)
          .append(',')
          .append(setting.interval)
          .append(',')
          .append(setting.wait)
          .append(',')
          .append(
              setting.message == null
                  ? ""
                  : Base64.getUrlEncoder()
                      .withoutPadding()
                      .encodeToString(setting.message.getBytes(StandardCharsets.UTF_8)))
          .append(',')
          .append(setting.targetX == null ? "" : setting.targetX)
          .append(',')
          .append(setting.targetY == null ? "" : setting.targetY)
          .append(',')
          .append(setting.targetZ == null ? "" : setting.targetZ)
          .append(',')
          .append(setting.gotoAllowTeleport)
          .append(',')
          .append(setting.gotoAllowDig)
          .append(',')
          .append(setting.gotoAllowUnreachableDig);
    }
    return encoded.toString();
  }

  private @NotNull List<ActionEntry> decodeActions(@NotNull String encoded) {
    if (encoded.isBlank()) {
      return List.of();
    }
    var actions = new ArrayList<ActionEntry>();
    for (var part : encoded.split(";")) {
      var fields = part.split(",", -1);
      if (fields.length < 9) {
        continue;
      }
      try {
        var setting =
            new ActionSetting(
                Integer.parseInt(fields[1]),
                Integer.parseInt(fields[3]),
                Integer.parseInt(fields[4]),
                fields[5].isEmpty()
                    ? null
                    : new String(Base64.getUrlDecoder().decode(fields[5]), StandardCharsets.UTF_8));
        setting.remains = Integer.parseInt(fields[2]);
        setting.targetX = fields[6].isEmpty() ? null : Double.parseDouble(fields[6]);
        setting.targetY = fields[7].isEmpty() ? null : Double.parseDouble(fields[7]);
        setting.targetZ = fields[8].isEmpty() ? null : Double.parseDouble(fields[8]);
        // Older snapshots stop at field 8; keep ActionSetting's defaults for missing flags.
        setting.gotoAllowTeleport = fields.length <= 9 || Boolean.parseBoolean(fields[9]);
        setting.gotoAllowDig = fields.length > 10 && Boolean.parseBoolean(fields[10]);
        setting.gotoAllowUnreachableDig = fields.length > 11 && Boolean.parseBoolean(fields[11]);
        actions.add(new ActionEntry(ActionType.valueOf(fields[0]), setting));
      } catch (RuntimeException e) {
        log.warning("Failed to decode restored action: " + part);
      }
    }
    return actions;
  }

  private record ActionEntry(@NotNull ActionType type, @NotNull ActionSetting setting) {}

  private record FeatureEntry(@NotNull Feature feature, @NotNull String value) {}

  private record Entry(
      @NotNull String name,
      @NotNull String creator,
      @NotNull String world,
      double x,
      double y,
      double z,
      float yaw,
      float pitch,
      @NotNull List<FeatureEntry> features,
      @NotNull List<ActionEntry> actions) {}
}
