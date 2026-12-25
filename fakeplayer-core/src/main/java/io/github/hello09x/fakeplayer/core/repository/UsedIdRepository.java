package io.github.hello09x.fakeplayer.core.repository;

import com.google.common.base.Throwables;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.devtools.core.utils.Exceptions;
import io.github.hello09x.fakeplayer.core.Main;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;

@Deprecated
@Singleton
public class UsedIdRepository {

  private static final Logger log = Main.getInstance().getLogger();

  /** 被 nameResolver 线程、区域线程与关闭时的主线程并发读写, 必须用并发集合 */
  private final Set<UUID> UUIDS = ConcurrentHashMap.newKeySet();

  @Inject
  public UsedIdRepository() {
    this.load();
  }

  public boolean contains(@NotNull UUID uuid) {
    return UUIDS.contains(uuid);
  }

  public void add(@NotNull UUID uuid) {
    UUIDS.add(uuid);
  }

  public void remove(@NotNull UUID uuid) {
    UUIDS.remove(uuid);
  }

  public boolean exists(@NotNull UUID uuid) {
    return UUIDS.contains(uuid);
  }

  /** 从文件里读取使用过的 UUIDs */
  public void load() {
    var file = new File(Main.getInstance().getDataFolder(), "used-uuids.txt");
    if (!file.exists() || !file.isFile()) {
      return;
    }

    try {
      for (var line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
        try {
          if (line.isBlank()) {
            continue;
          }
          this.UUIDS.add(UUID.fromString(line.trim()));
        } catch (Throwable ignored) {
          log.warning("used-uuids.txt contains illegal UUID: " + line);
        }
      }
    } catch (IOException e) {
      log.warning("Failed to read used-uuids.txt\n" + Throwables.getStackTraceAsString(e));
    }
  }

  /** 将使用过的 UUIDs 写入文件 */
  public void saveAll() {
    var folder = Main.getInstance().getDataFolder();
    if (!folder.exists() && !folder.mkdirs()) {
      return;
    }
    var file = new File(folder, "used-uuids.txt");

    // 先取一致快照再写盘, 避免写文件期间后台线程仍在增删集合
    var lines = new ArrayList<String>(UUIDS.size());
    for (var uuid : UUIDS) {
      lines.add(uuid.toString());
    }
    try {
      Files.write(
          file.toPath(),
          lines,
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING);
    } catch (IOException e) {
      log.warning("Failed to save used-uuids.txt\n" + Throwables.getStackTraceAsString(e));
    }
  }

  public void onDisable() {
    Exceptions.suppress(Main.getInstance(), this::saveAll);
  }
}
