package io.github.endlesspixel.fakeplayer.core.http;

import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.endlesspixel.fakeplayer.core.manager.AutoScheduleManager;
import io.github.endlesspixel.fakeplayer.core.manager.ProxySyncManager;
import io.github.endlesspixel.fakeplayer.core.manager.TpsAdaptiveLimitManager;
import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.entity.FakeplayerTicker;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerPingSetter;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.script.ScriptConfig;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** 玩家生命周期与批量类 HTTP handler。 */
final class HttpPlayerHandler extends HttpSupport {

  /** 全量 /status 的快照缓存时长 (毫秒) */
  private static final long STATUS_SNAPSHOT_TTL_MS = 1000L;

  private final Object statusLock = new Object();

  /** 最近一次全量 /status 的快照 */
  private volatile StatusSnapshot statusSnapshot;

  private final @Nullable HttpEventManager events;

  private record StatusSnapshot(long at, int count, String body, Set<String> blocked) {}

  HttpPlayerHandler(
      FakeplayerManager manager,
      FakeplayerConfig config,
      ActionManager actionManager,
      NMSBridge bridge,
      FakeplayerList playerList,
      FakeplayerPingSetter pingSetter,
      PluginTranslator translator,
      AiChatManager aiChatManager,
      AiChatConfig aiChatConfig) {
    this(
        manager,
        config,
        actionManager,
        bridge,
        playerList,
        pingSetter,
        translator,
        aiChatManager,
        aiChatConfig,
        null);
  }

  HttpPlayerHandler(
      FakeplayerManager manager,
      FakeplayerConfig config,
      ActionManager actionManager,
      NMSBridge bridge,
      FakeplayerList playerList,
      FakeplayerPingSetter pingSetter,
      PluginTranslator translator,
      AiChatManager aiChatManager,
      AiChatConfig aiChatConfig,
      @Nullable HttpEventManager events) {
    super(
        manager,
        config,
        actionManager,
        bridge,
        playerList,
        pingSetter,
        translator,
        aiChatManager,
        aiChatConfig);
    this.events = events;
  }

  public void handleList(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminList())) {
      return;
    }
    var names =
        manager.getAll().stream()
            .map(Player::getName)
            .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
    names.addAll(Main.getInstance().getPacketFakeplayerManager().getNames());
    logCall(ex, 200, "success", names.size() + " fake player(s)");
    send(ex, 200, "application/json", "{\"fakeplayer\":" + toJsonArray(names) + "}");
  }

  public void handleSpawn(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminSpawn())) {
      return;
    }
    var name = query(ex, "name");
    if (name == null || name.isBlank()) {
      sendJson(ex, 400, "failure", "Name is required");
      return;
    }

    if (rejectBlocked(ex, name, decorateName(name))) {
      return;
    }

    var online = Bukkit.getPlayerExact(name);
    if (online != null && manager.get(name) == null) {
      sendJson(ex, 400, "failure", "The dummy's name conflicts with that of an actual player.");
      return;
    }
    if (manager.get(name) != null) {
      sendJson(ex, 400, "failure", "The dummy is already online.");
      return;
    }
    var packetManager = Main.getInstance().getPacketFakeplayerManager();
    if (packetManager != null && packetManager.isFake(name)) {
      sendJson(ex, 400, "failure", "The dummy is already online.");
      return;
    }

    var location = Bukkit.getWorlds().get(0).getSpawnLocation().clone();
    var lifespan =
        Optional.ofNullable(config.getLifespan())
            .map(Duration::toMillis)
            .orElse(FakeplayerTicker.NON_REMOVE_AT);
    var future = manager.spawnAsync(Bukkit.getConsoleSender(), name, location, lifespan);
    try {
      var player = future.get(15, TimeUnit.SECONDS);
      if (player == null) {
        sendJson(ex, 500, "failure", "Spawn failed");
      } else {
        sendJson(ex, 200, "success", null);
      }
    } catch (TimeoutException e) {
      // 生成仍在后台继续, 只是这次请求等不到结果了
      future.cancel(false);
      sendJson(ex, 504, "failure", "Spawn is still in progress, check /list later");
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleKick(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminKick())) {
      return;
    }
    var name = query(ex, "name");
    if (name == null || name.isBlank()) {
      sendJson(ex, 400, "failure", "Name is required");
      return;
    }
    if (rejectBlocked(ex, name)) {
      return;
    }
    var removed = manager.remove(name, "Removed via HTTP admin");
    var packetManager = Main.getInstance().getPacketFakeplayerManager();
    var packetRemoved = packetManager != null && packetManager.remove(name) != null;
    if (removed || packetRemoved) {
      sendJson(ex, 200, "success", null);
    } else {
      sendJson(ex, 400, "failure", "Dummies do not exist.");
    }
  }

  public void handleKill(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminKill())) {
      return;
    }
    var name = query(ex, "name");
    if (name == null || name.isBlank()) {
      sendJson(ex, 400, "failure", "Name is required");
      return;
    }
    if (rejectBlocked(ex, name)) {
      return;
    }
    var fake = manager.get(name);
    if (fake == null) {
      sendJson(ex, 400, "failure", "The dummy does not exist.");
      return;
    }
    if (rejectBlocked(ex, fake.getName())) {
      return;
    }
    try {
      var killed =
          callOnEntity(
              fake,
              () -> {
                if (fake.isDead()) {
                  return false;
                }
                fake.setHealth(0D);
                return true;
              });
      if (Boolean.FALSE.equals(killed)) {
        sendJson(ex, 400, "failure", "The dummy is already dead.");
        return;
      }
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleStatus(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminStatus())) {
      return;
    }
    var name = query(ex, "name");
    try {
      if (name == null || name.isBlank()) {
        var snapshot = this.getFullStatus(ex);
        logCall(ex, 200, "success", snapshot.count() + " fake player(s)");
        send(ex, 200, "application/json", snapshot.body());
        return;
      }
      if (rejectBlocked(ex, name)) {
        return;
      }
      var fake = manager.get(name);
      if (fake == null) {
        sendJson(ex, 400, "failure", "The dummy does not exist.");
        return;
      }
      if (rejectBlocked(ex, fake.getName())) {
        return;
      }
      // statusOf 读取位置/血量/背包等实体状态, 必须在假人所属实体线程采集
      var status = callOnEntity(fake, () -> statusOf(fake));
      logCall(ex, 200, "success", "1 fake player(s)");
      send(ex, 200, "application/json", "{\"fakeplayer\":" + toJson(List.of(status)) + "}");
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  /**
   * 不带 name 的全量 /status。
   *
   * <p>主线程需要逐个假人读取约 30 个状态字段, 监控高频轮询会把开销放大; 短时复用同一份快照, 并发请求也只触发一次采集。
   */
  private StatusSnapshot getFullStatus(Exchange ex) throws Exception {
    var blocked = effectiveBlockedPlayers(ex);
    var snapshot = this.statusSnapshot;
    if (snapshot != null
        && snapshot.blocked().equals(blocked)
        && System.currentTimeMillis() - snapshot.at() < STATUS_SNAPSHOT_TTL_MS) {
      return snapshot;
    }
    synchronized (this.statusLock) {
      snapshot = this.statusSnapshot;
      if (snapshot != null
          && snapshot.blocked().equals(blocked)
          && System.currentTimeMillis() - snapshot.at() < STATUS_SNAPSHOT_TTL_MS) {
        return snapshot;
      }
      var list =
          callSync(
              () -> {
                var players = manager.getAll();
                var statuses = new ArrayList<Map<String, Object>>(players.size());
                for (var fake : players) {
                  if (!blocked.contains(fake.getName().toLowerCase(java.util.Locale.ROOT))) {
                    statuses.add(statusOf(fake));
                  }
                }
                return statuses;
              });
      snapshot =
          new StatusSnapshot(
              System.currentTimeMillis(),
              list.size(),
              "{\"fakeplayer\":" + toJson(list) + "}",
              blocked);
      this.statusSnapshot = snapshot;
      return snapshot;
    }
  }

  public void handleInfo(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminInfo())) {
      return;
    }
    try {
      var info =
          callSync(
              () -> {
                var map = new LinkedHashMap<String, Object>();
                map.put("plugin", Main.getInstance().getPluginMeta().getVersion());
                map.put("minecraft", Bukkit.getMinecraftVersion());
                map.put("server", Bukkit.getName());
                map.put("server-version", Bukkit.getVersion());
                map.put(
                    "fakeplayer",
                    manager.getSize()
                        + Main.getInstance().getPacketFakeplayerManager().getAll().size());
                map.put("online-players", Bukkit.getOnlinePlayers().size());
                map.put("server-limit", config.getServerLimit());
                map.put("player-limit", config.getPlayerLimit());
                map.put("forced-execution", config.isForcedExecution());
                var totals =
                    Main.getInstance()
                        .getInjector()
                        .getInstance(ProxySyncManager.class)
                        .getTotals();
                if (totals != null) {
                  map.put("network-fakeplayer", totals.fakePlayers());
                  map.put("network-online-players", totals.onlinePlayers());
                }
                return map;
              });
      logCall(ex, 200, "success", info.get("fakeplayer") + " fake player(s)");
      send(ex, 200, "application/json", toJson(info));
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleReload(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminReload())) {
      return;
    }
    try {
      // 重载涉及 Bukkit 世界/队伍等主线程状态, 统一放到全局(主)线程执行
      var outOfDate =
          callSync(
              () -> {
                config.reload();
                statusSnapshot = null;
                if (events != null) {
                  events.reload();
                }
                aiChatConfig.reload();
                Main.getInjector().getInstance(ScriptConfig.class).reload();
                Main.getInstance().getEconomyService().reload();
                Main.getInstance().getPacketFakeplayerManager().reload();
                pingSetter.restart();
                Main.getInstance().getTabTeamManager().rebuild();
                Main.getInjector().getInstance(TpsAdaptiveLimitManager.class).reload();
                Main.getInjector().getInstance(AutoScheduleManager.class).reload();
                Main.getInjector().getInstance(ProxySyncManager.class).reload();
                translator.reload();
                return config.isConfigFileOutOfDate();
              });
      sendJson(
          ex, 200, "success", outOfDate ? "Config reloaded, but config.yml is out of date" : null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleRespawn(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminRespawn())) {
      return;
    }
    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }
    try {
      if (!callOnEntity(fake, fake::isDead)) {
        sendJson(ex, 400, "failure", "The dummy is not dead.");
        return;
      }
      callOnEntity(fake, () -> manager.respawn(fake));
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleKickAll(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminBatch())) {
      return;
    }
    try {
      var count =
          callSync(
              () -> {
                var removed =
                    manager.removeAll(
                        "Removed via HTTP admin", player -> !isBlockedName(ex, player.getName()));
                var packetManager = Main.getInstance().getPacketFakeplayerManager();
                if (packetManager != null) {
                  for (var packetName : packetManager.getNames()) {
                    if (isBlockedName(ex, packetName)) {
                      continue;
                    }
                    if (packetManager.remove(packetName) != null) {
                      removed++;
                    }
                  }
                }
                return removed;
              });
      sendJson(ex, 200, successWithCount(count));
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleKillAll(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminBatch())) {
      return;
    }
    try {
      var fakes = callSync(manager::getAll);
      var killed =
          runPerEntityOnOwnThread(
              fakes,
              fake -> {
                if (fake.isDead() || isBlockedName(ex, fake.getName())) {
                  return false;
                }
                fake.setHealth(0D);
                return true;
              });
      sendJson(ex, 200, successWithCount(killed));
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleSayAll(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminBatch())) {
      return;
    }
    var message = query(ex, "message");
    if (message == null || message.isBlank()) {
      sendJson(ex, 400, "failure", "Message is required");
      return;
    }
    try {
      var fakes = callSync(manager::getAll);
      var said =
          runPerEntityOnOwnThread(
              fakes,
              fake -> {
                if (isBlockedName(ex, fake.getName())) {
                  return false;
                }
                var setting = ActionSetting.once().clone();
                setting.message = message;
                actionManager.setAction(fake, ActionType.SAY, setting);
                return true;
              });
      sendJson(ex, 200, successWithCount(said));
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  /** Folia 下实体写入只能在各自实体线程执行; 并发派发后只等一次 latch, 避免逐个 callOnEntity 串行往返。 */
  private static int runPerEntityOnOwnThread(List<Player> fakes, Predicate<Player> action)
      throws InterruptedException {
    if (fakes.isEmpty()) {
      return 0;
    }
    var remaining = new CountDownLatch(fakes.size());
    var succeeded = new AtomicInteger();
    for (var fake : fakes) {
      TaskHandle scheduled =
          Schedulers.entity(
              Main.getInstance(),
              fake,
              () -> {
                try {
                  if (action.test(fake)) {
                    succeeded.incrementAndGet();
                  }
                } catch (Throwable ignored) {
                  // 单只假人失败不中断其余批量操作
                } finally {
                  remaining.countDown();
                }
              });
      if (scheduled == null) {
        remaining.countDown();
      }
    }
    remaining.await(Schedulers.AWAIT_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
    return succeeded.get();
  }
}
