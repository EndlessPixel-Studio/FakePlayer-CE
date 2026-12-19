package io.github.hello09x.fakeplayer.core.manager;

import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.entity.Fakeplayer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

@Singleton
public class FakeplayerList {

  // EasyBot 等第三方插件反射读这个字段，并用原始大小写的玩家名 containsKey。
  // 本插件直接用原始大小写存 key, 并发跳表的大小写不敏感比较器保证两边都能命中（issue #132）。
  // 读路径无锁, 仅 add/remove 同步。
  private final Map<String, Fakeplayer> playersByName =
      new ConcurrentSkipListMap<>(String.CASE_INSENSITIVE_ORDER);
  private final Map<UUID, Fakeplayer> playersByUUID = new ConcurrentHashMap<>();
  private final Map<String, CopyOnWriteArrayList<Fakeplayer>> playersByCreator =
      new ConcurrentHashMap<>();

  /** getAll() 的懒加载快照: 读多写少, 无变更时所有调用共享同一个不可变列表 */
  private volatile List<Fakeplayer> snapshot = List.of();

  private volatile boolean snapshotDirty = true;

  /** 只读 Player 快照, 供占位符、API 和周期任务复用 */
  private volatile List<Player> playersSnapshot = List.of();

  private volatile boolean playersSnapshotDirty = true;

  /**
   * 添加一个假人到假人清单
   *
   * @param player 假人
   */
  public synchronized boolean add(@NotNull Fakeplayer player) {
    var name = player.getName();
    if (this.playersByName.containsKey(name) || this.playersByUUID.containsKey(player.getUUID())) {
      return false;
    }
    this.playersByName.put(name, player);
    this.playersByUUID.put(player.getUUID(), player);
    this.playersByCreator
        .computeIfAbsent(player.getCreator().getName(), key -> new CopyOnWriteArrayList<>())
        .add(player);
    this.snapshotDirty = true;
    this.playersSnapshotDirty = true;
    return true;
  }

  /**
   * 通过假人的名称获取假人
   *
   * @param name 名称
   * @return 假人
   */
  public @Nullable Fakeplayer getByName(@NotNull String name) {
    return this.playersByName.get(name);
  }

  /**
   * 通过 UUID 获取假人
   *
   * @param uuid UUID
   * @return 假人
   */
  public @Nullable Fakeplayer getByUUID(@NotNull UUID uuid) {
    return this.playersByUUID.get(uuid);
  }

  /**
   * 获取创建者创建的所有假人
   *
   * @param creator 创建者
   * @return 假人
   */
  public @NotNull @Unmodifiable List<Fakeplayer> getByCreator(@NotNull String creator) {
    var players = this.playersByCreator.get(creator);
    return players == null ? Collections.emptyList() : List.copyOf(players);
  }

  /**
   * 移除一个假人
   *
   * @param player 假人
   */
  public synchronized boolean remove(@NotNull Fakeplayer player) {
    var name = player.getName();
    if (this.playersByName.get(name) != player
        || this.playersByUUID.get(player.getUUID()) != player) {
      return false;
    }
    this.playersByName.remove(name);
    this.playersByUUID.remove(player.getUUID());
    var creator = player.getCreator().getName();
    var players = this.playersByCreator.get(creator);
    if (players != null) {
      players.remove(player);
      if (players.isEmpty()) {
        this.playersByCreator.remove(creator, players);
      }
    }
    this.snapshotDirty = true;
    this.playersSnapshotDirty = true;
    return true;
  }

  /**
   * 获取创建者创建的数量
   *
   * @param creator 创建者
   * @return 数量
   */
  public int countByCreator(@NotNull String creator) {
    var players = this.playersByCreator.get(creator);
    return players == null ? 0 : players.size();
  }

  /**
   * 获取所有假人
   *
   * @return 假人
   */
  public @NotNull @Unmodifiable List<Fakeplayer> getAll() {
    if (!this.snapshotDirty) {
      return this.snapshot;
    }
    synchronized (this) {
      if (this.snapshotDirty) {
        this.snapshot = List.copyOf(this.playersByUUID.values());
        this.snapshotDirty = false;
      }
      return this.snapshot;
    }
  }

  public @NotNull @Unmodifiable List<Player> getAllPlayers() {
    if (!this.playersSnapshotDirty) {
      return this.playersSnapshot;
    }
    synchronized (this) {
      if (this.playersSnapshotDirty) {
        var players = new ArrayList<Player>(this.playersByUUID.size());
        for (var fake : this.playersByUUID.values()) {
          var player = fake.getPlayer();
          if (player != null) {
            players.add(player);
          }
        }
        this.playersSnapshot = List.copyOf(players);
        this.playersSnapshotDirty = false;
      }
      return this.playersSnapshot;
    }
  }

  public @NotNull Stream<Fakeplayer> stream() {
    return getAll().stream();
  }

  public int getSize() {
    return this.playersByUUID.size();
  }
}
