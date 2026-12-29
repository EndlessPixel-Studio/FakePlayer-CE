package io.github.hello09x.fakeplayer.core.script;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.config.ConfigUpdater;
import io.github.hello09x.fakeplayer.core.Main;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import lombok.Getter;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;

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
    this.version = 2;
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
    var fakePlayers = yaml.getStringList("fp-cmd-blacklist.fakeplayers");
    var rulesSection = yaml.getConfigurationSection("fp-cmd-blacklist.rules");
    if (rulesSection == null) {
      return new FpCmdBlacklist(fakePlayers, Map.of());
    }
    var rules = new LinkedHashMap<String, List<String>>();
    for (var key : rulesSection.getKeys(false)) {
      var raw = rulesSection.get(key);
      if (raw instanceof String single) {
        rules.put(key, List.of(single));
      } else if (rulesSection.isConfigurationSection(key)) {
        log.warning(FILE_NAME + ": fp-cmd-blacklist.rules." + key + " 必须是命令列表，已忽略");
      } else {
        rules.put(key, rulesSection.getStringList(key));
      }
    }
    return new FpCmdBlacklist(fakePlayers, rules);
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
