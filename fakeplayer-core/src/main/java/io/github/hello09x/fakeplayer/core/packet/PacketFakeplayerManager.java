package io.github.hello09x.fakeplayer.core.packet;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerTabTeamManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 管理只存在于 Tab / 聊天层的假人，不创建服务端实体。 */
@Singleton
public class PacketFakeplayerManager {

  public enum SpawnResult {
    OK,
    UNSUPPORTED,
    INVALID_NAME,
    EXISTS,
    LIMIT
  }

  // 玩家名大小写不敏感; 跳表读路径无锁, 也避免 find 的 O(N) 扫描
  private final ConcurrentSkipListMap<String, PacketFakeplayer> byName =
      new ConcurrentSkipListMap<>(String.CASE_INSENSITIVE_ORDER);
  private final ConcurrentHashMap<UUID, PacketFakeplayer> byUuid = new ConcurrentHashMap<>();

  /** getAll()/getNames() 的懒加载快照, 避免占位符等高频调用反复排序和分配 */
  private volatile List<PacketFakeplayer> sortedSnapshot = List.of();

  private volatile List<String> namesSnapshot = List.of();

  private volatile boolean snapshotDirty = true;
  private final PacketOnlyPackets packets;
  private final FakeplayerConfig config;
  private final FakeplayerManager entityManager;
  private final FakeplayerTabTeamManager tabTeamManager;

  @Inject
  public PacketFakeplayerManager(
      FakeplayerConfig config,
      FakeplayerManager entityManager,
      FakeplayerTabTeamManager tabTeamManager) {
    this.config = config;
    this.entityManager = entityManager;
    this.tabTeamManager = tabTeamManager;
    this.packets = new PacketOnlyPackets(Main.getInstance().getLogger());
    if (!packets.isSupported()) {
      Main.getInstance()
          .getLogger()
          .warning("Packet-only mode will stay disabled: " + packets.description());
    }
  }

  // 修改索引与 ensureSnapshot 共用 this 锁: 否则 snapshotDirty=true 可能被并发的快照构建覆盖成 false,
  // 新建的 packet-only 假人会从 getAll()/getNames() 中永久消失直到下次变更。
  public synchronized @NotNull SpawnResult spawn(
      @NotNull CommandSender sender, @NotNull String name) {
    if (!packets.isSupported()) {
      return SpawnResult.UNSUPPORTED;
    }
    if (name.isBlank() || name.length() > 16 || !config.getNamePattern().matcher(name).matches()) {
      return SpawnResult.INVALID_NAME;
    }
    if (nameExists(name)) {
      return SpawnResult.EXISTS;
    }
    if (config.getPacketOnlyMax() > 0 && byName.size() >= config.getPacketOnlyMax()) {
      return SpawnResult.LIMIT;
    }

    var fake =
        new PacketFakeplayer(
            name,
            UUID.nameUUIDFromBytes(("packet-fakeplayer:" + name).getBytes(StandardCharsets.UTF_8)),
            sender.getName(),
            config.getPacketOnlyLatency());
    byName.put(name, fake);
    byUuid.put(fake.uuid(), fake);
    this.snapshotDirty = true;
    Schedulers.global(Main.getInstance(), () -> packets.show(List.of(fake)));
    tabTeamManager.assign(fake.name(), fake.uuid());
    return SpawnResult.OK;
  }

  public synchronized @Nullable PacketFakeplayer remove(@NotNull String name) {
    var fake = find(name);
    if (fake == null) {
      return null;
    }
    byName.remove(fake.name(), fake);
    byUuid.remove(fake.uuid(), fake);
    this.snapshotDirty = true;
    Schedulers.global(Main.getInstance(), () -> packets.remove(List.of(fake.uuid())));
    tabTeamManager.unassign(fake.name(), fake.uuid());
    return fake;
  }

  public boolean say(@NotNull String name, @NotNull String message) {
    var fake = find(name);
    if (fake == null || message.isBlank()) {
      return false;
    }
    Schedulers.global(
        Main.getInstance(),
        () -> {
          // The fake may have been removed while this task was queued.
          if (byUuid.get(fake.uuid()) != fake) {
            return;
          }
          Bukkit.getServer()
              .sendMessage(
                  net.kyori.adventure.text.Component.text("<" + fake.name() + "> " + message));
        });
    return true;
  }

  public @NotNull List<PacketFakeplayer> getAll() {
    this.ensureSnapshot();
    return this.sortedSnapshot;
  }

  public @NotNull List<String> getNames() {
    this.ensureSnapshot();
    return this.namesSnapshot;
  }

  private void ensureSnapshot() {
    if (!this.snapshotDirty) {
      return;
    }
    synchronized (this) {
      if (!this.snapshotDirty) {
        return;
      }
      var sorted =
          byName.values().stream().sorted(Comparator.comparing(PacketFakeplayer::name)).toList();
      this.sortedSnapshot = sorted;
      this.namesSnapshot = sorted.stream().map(PacketFakeplayer::name).toList();
      this.snapshotDirty = false;
    }
  }

  public boolean isFake(@NotNull String name) {
    return find(name) != null;
  }

  public boolean isFake(@NotNull UUID uuid) {
    return byUuid.containsKey(uuid);
  }

  public void resync(@NotNull Player viewer) {
    if (!packets.isSupported()) {
      return;
    }
    var all = List.copyOf(getAll());
    Schedulers.globalLater(Main.getInstance(), 1, () -> this.showStillPresent(viewer, all));
    Schedulers.globalLater(Main.getInstance(), 20, () -> this.showStillPresent(viewer, all));
  }

  private void showStillPresent(@NotNull Player viewer, @NotNull List<PacketFakeplayer> snapshot) {
    if (!viewer.isOnline()) {
      return;
    }
    // Filter against the live map: a fake removed during the 1/20 tick delay must not be
    // re-added to the viewer's tab list as a ghost entry.
    var alive = snapshot.stream().filter(fake -> byUuid.get(fake.uuid()) == fake).toList();
    if (!alive.isEmpty()) {
      packets.show(alive, viewer);
    }
  }

  public synchronized void reload() {
    if (packets.isSupported() && !byName.isEmpty()) {
      var latency = config.getPacketOnlyLatency();
      var updated = new ArrayList<PacketFakeplayer>();
      for (var old : new ArrayList<>(byName.values())) {
        if (old.latency() == latency) {
          continue;
        }
        var replacement = new PacketFakeplayer(old.name(), old.uuid(), old.creatorName(), latency);
        byName.put(replacement.name(), replacement);
        byUuid.put(replacement.uuid(), replacement);
        updated.add(replacement);
      }
      if (!updated.isEmpty()) {
        this.snapshotDirty = true;
        Schedulers.global(Main.getInstance(), () -> packets.show(updated));
      }
    }
  }

  public synchronized void clear() {
    var all = new ArrayList<>(getAll());
    var ids = new ArrayList<>(byUuid.keySet());
    byName.clear();
    byUuid.clear();
    this.snapshotDirty = true;
    Schedulers.global(Main.getInstance(), () -> packets.remove(ids));
    for (var fake : all) {
      tabTeamManager.unassign(fake.name(), fake.uuid());
    }
  }

  public @NotNull String description() {
    return packets.description();
  }

  private boolean nameExists(@NotNull String name) {
    if (find(name) != null) {
      return true;
    }
    if (Bukkit.getPlayerExact(name) != null) {
      return true;
    }
    return entityManager.get(name) != null;
  }

  /** 按名称查找: 与 Bukkit/实体假人一致, 玩家名不区分大小写。 */
  private @Nullable PacketFakeplayer find(@NotNull String name) {
    return byName.get(name);
  }
}
