package io.github.hello09x.fakeplayer.core.compat.login;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;

/**
 * 记录本插件为假人临时注册的 AuthMe 账号。
 *
 * <p>AuthMe 6 的 {@code forceLogin} 对没有数据库账号的玩家无效, 因此假人需要临时账号; 记录名字后
 * 退出时才能安全反注册, 同时避免把同名真人账号误当成假人账号处理。
 */
public final class AuthMeBotAccountStore {

  private final Path file;
  private final Set<String> names = new LinkedHashSet<>();
  private boolean dirty;

  public AuthMeBotAccountStore(@NotNull Path dataDirectory) {
    this.file = dataDirectory.resolve("authme-bot-accounts.yml");
    load();
  }

  private void load() {
    if (!Files.isRegularFile(file)) {
      return;
    }
    var yaml = YamlConfiguration.loadConfiguration(file.toFile());
    for (var raw : yaml.getStringList("accounts")) {
      var name = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
      if (!name.isEmpty()) {
        names.add(name);
      }
    }
  }

  public synchronized boolean contains(@NotNull String name) {
    return names.contains(normalize(name));
  }

  public synchronized boolean add(@NotNull String name) {
    if (!names.add(normalize(name))) {
      return false;
    }
    dirty = true;
    return true;
  }

  public synchronized boolean remove(@NotNull String name) {
    if (!names.remove(normalize(name))) {
      return false;
    }
    dirty = true;
    return true;
  }

  public synchronized @NotNull Set<String> snapshot() {
    return Set.copyOf(names);
  }

  public synchronized void clear() {
    if (!names.isEmpty()) {
      names.clear();
      dirty = true;
    }
    persistIfNeeded();
  }

  public synchronized void persistIfNeeded() {
    if (!dirty) {
      return;
    }
    try {
      Files.createDirectories(file.getParent());
      var yaml = new YamlConfiguration();
      yaml.set("accounts", new java.util.ArrayList<>(names));
      yaml.save(file.toFile());
      dirty = false;
    } catch (IOException e) {
      // 落盘失败只影响崩溃后的残留清理, 不影响本次会话的假人登录
    }
  }

  private static @NotNull String normalize(@NotNull String name) {
    return name.trim().toLowerCase(Locale.ROOT);
  }
}
