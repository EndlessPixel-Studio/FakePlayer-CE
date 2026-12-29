package io.github.hello09x.fakeplayer.core.script;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.config.ConfigUpdater;
import io.github.hello09x.fakeplayer.core.Main;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import lombok.Getter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 脚本命令策略, 独立存放于 {@code script.yml} */
@Getter
@Singleton
public class ScriptConfig {

  public static final String FILE_NAME = "script.yml";

  private static final Logger log = Main.getInstance().getLogger();

  private int version;

  private boolean fpCmdEnabled;

  private boolean scriptAllowFpCmd;

  private Map<String, Boolean> scriptCommands;

  private Map<String, Boolean> fpCmdCommands;

  private FpCmdBlacklist fpCmdBlacklist;

  private volatile ScriptCommandPolicy policy;

  @Inject
  public ScriptConfig() {
    this.reload();
  }

  public void reload() {
    var folder = Main.getInstance().getDataFolder();
    var file = new File(folder, FILE_NAME);
    if (!file.isFile()) {
      folder.mkdirs();
      try {
        Main.getInstance().saveResource(FILE_NAME, false);
      } catch (IllegalArgumentException e) {
        log.warning("缺少内置资源 " + FILE_NAME + "，脚本与 /fp cmd 使用默认命令策略");
        this.applyDefaults();
        return;
      }
    }

    try {
      var result = ConfigUpdater.update(Main.getInstance(), FILE_NAME);
      if (result.changed()) {
        log.info(
            FILE_NAME
                + " 已补齐 "
                + result.added().size()
                + " 项缺失配置并升级到模板 v"
                + result.templateVersion()
                + ", 原文件备份为 "
                + (result.backup() == null ? "无" : result.backup().getFileName()));
      }
      if (!result.conflicts().isEmpty()) {
        log.warning(FILE_NAME + " 存在结构冲突，以下配置项保持原样: " + result.conflicts());
      }
    } catch (IOException | InvalidConfigurationException e) {
      log.warning("升级 " + FILE_NAME + " 失败: " + e.getMessage());
    }

    var yaml = YamlConfiguration.loadConfiguration(file);
    this.version = yaml.getInt("version", 0);
    this.fpCmdEnabled = yaml.getBoolean("fp-cmd-enabled", true);
    this.scriptAllowFpCmd = yaml.getBoolean("script-allow-fp-cmd", false);
    this.scriptCommands = readRules(yaml, "script-commands", defaultScriptCommands());
    this.fpCmdCommands = readRules(yaml, "fp-cmd-commands", defaultFpCmdCommands());
    this.fpCmdBlacklist = readFpCmdBlacklist(yaml);
    this.policy =
        new ScriptCommandPolicy(
            this.fpCmdEnabled,
            this.scriptAllowFpCmd,
            this.scriptCommands,
            this.fpCmdCommands,
            this.fpCmdBlacklist);
  }

  private void applyDefaults() {
    this.version = 3;
    this.fpCmdEnabled = true;
    this.scriptAllowFpCmd = false;
    this.scriptCommands = defaultScriptCommands();
    this.fpCmdCommands = defaultFpCmdCommands();
    this.fpCmdBlacklist = FpCmdBlacklist.EMPTY;
    this.policy =
        new ScriptCommandPolicy(
            this.fpCmdEnabled,
            this.scriptAllowFpCmd,
            this.scriptCommands,
            this.fpCmdCommands,
            this.fpCmdBlacklist);
  }

  private static @NotNull FpCmdBlacklist readFpCmdBlacklist(@NotNull YamlConfiguration yaml) {
    var permissionPrefix =
        yaml.getString(
            "fp-cmd-blacklist.group-permission-prefix",
            FpCmdBlacklist.DEFAULT_GROUP_PERMISSION_PREFIX);
    var onlyGroups = stringList(yaml.get("fp-cmd-blacklist.only-groups"));
    var exceptGroups = stringList(yaml.get("fp-cmd-blacklist.except-groups"));

    var fakePlayerBans = new ArrayList<FpCmdBlacklist.PlayerBan>();
    for (var item : yaml.getList("fp-cmd-blacklist.fakeplayers", List.of())) {
      if (item instanceof String name) {
        fakePlayerBans.add(new FpCmdBlacklist.PlayerBan(name, List.of(), List.of()));
      } else if (item instanceof ConfigurationSection || item instanceof Map<?, ?>) {
        var rawPattern = childValue(item, "pattern");
        fakePlayerBans.add(
            new FpCmdBlacklist.PlayerBan(
                rawPattern == null ? "" : rawPattern.toString(),
                stringList(childValue(item, "only-groups")),
                stringList(childValue(item, "except-groups"))));
      } else {
        log.warning(
            FILE_NAME + ": fp-cmd-blacklist.fakeplayers 中的条目必须是字符串或含 pattern 的节，已忽略: " + item);
      }
    }

    var commandBans = new ArrayList<FpCmdBlacklist.CommandBan>();
    var rulesSection = yaml.getConfigurationSection("fp-cmd-blacklist.rules");
    if (rulesSection != null) {
      for (var key : rulesSection.getKeys(false)) {
        var raw = rulesSection.get(key);
        if (raw instanceof ConfigurationSection || raw instanceof Map<?, ?>) {
          var commands = stringList(childValue(raw, "commands"));
          if (commands.isEmpty()) {
            log.warning(FILE_NAME + ": fp-cmd-blacklist.rules." + key + " 缺少有效的 commands 列表，已忽略");
            continue;
          }
          commandBans.add(
              new FpCmdBlacklist.CommandBan(
                  key,
                  commands,
                  stringList(childValue(raw, "only-groups")),
                  stringList(childValue(raw, "except-groups"))));
        } else {
          var commands = stringList(raw);
          if (!commands.isEmpty()) {
            commandBans.add(new FpCmdBlacklist.CommandBan(key, commands, List.of(), List.of()));
          } else {
            log.warning(
                FILE_NAME + ": fp-cmd-blacklist.rules." + key + " 必须是命令列表、单个字符串或含 commands 的节，已忽略");
          }
        }
      }
    }

    return new FpCmdBlacklist(
        permissionPrefix, onlyGroups, exceptGroups, fakePlayerBans, commandBans);
  }

  // Bukkit 的 getList 不会把列表元素里的 Map 包装成 ConfigurationSection，两种类型都要兼容
  private static @Nullable Object childValue(@NotNull Object container, @NotNull String key) {
    if (container instanceof ConfigurationSection section) {
      return section.get(key);
    }
    if (container instanceof Map<?, ?> map) {
      return map.get(key);
    }
    return null;
  }

  private static @NotNull List<String> stringList(@Nullable Object raw) {
    if (raw instanceof String single) {
      return single.isBlank() ? List.of() : List.of(single);
    }
    if (!(raw instanceof List<?> list)) {
      return List.of();
    }
    var result = new ArrayList<String>(list.size());
    for (var item : list) {
      if (item instanceof String s && !s.isBlank()) {
        result.add(s);
      }
    }
    return List.copyOf(result);
  }

  private @NotNull Map<String, Boolean> readRules(
      @NotNull YamlConfiguration yaml,
      @NotNull String path,
      @NotNull Map<String, Boolean> defaults) {
    var section = yaml.getConfigurationSection(path);
    if (section == null) {
      return defaults;
    }
    var rules = new LinkedHashMap<String, Boolean>();
    for (var key : section.getKeys(false)) {
      var value = section.get(key);
      if (value instanceof Boolean allowed) {
        rules.put(key, allowed);
      } else {
        log.warning(FILE_NAME + ": " + path + "." + key + " 必须是 true 或 false，已忽略");
      }
    }
    return Collections.unmodifiableMap(rules);
  }

  private static @NotNull Map<String, Boolean> defaultScriptCommands() {
    return rules(
        "scoreboard",
        "scoreboard objectives",
        "scoreboard players",
        "function",
        "execute",
        "say",
        "tellraw",
        "give",
        "tp",
        "teleport");
  }

  private static @NotNull Map<String, Boolean> defaultFpCmdCommands() {
    return rules(
        "scoreboard",
        "scoreboard objectives",
        "scoreboard players",
        "function",
        "execute",
        "op",
        "deop",
        "stop",
        "ban",
        "kick");
  }

  private static @NotNull Map<String, Boolean> rules(@NotNull String... keys) {
    var rules = new LinkedHashMap<String, Boolean>();
    for (var key : keys) {
      rules.put(key, false);
    }
    return Collections.unmodifiableMap(rules);
  }
}
