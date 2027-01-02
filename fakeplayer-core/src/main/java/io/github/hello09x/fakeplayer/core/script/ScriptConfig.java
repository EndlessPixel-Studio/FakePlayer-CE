package io.github.hello09x.fakeplayer.core.script;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.config.ConfigUpdater;
import io.github.hello09x.fakeplayer.core.Main;
import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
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

  private List<ScriptTrigger> triggers = List.of();

  private volatile ScriptCommandPolicy policy;

  private static final Set<String> SUPPORTED_EVENTS =
      Set.of("spawn", "death", "remove", "chat", "tps", "schedule");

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
    this.triggers = readTriggers(yaml);
    this.policy =
        new ScriptCommandPolicy(
            this.fpCmdEnabled,
            this.scriptAllowFpCmd,
            this.scriptCommands,
            this.fpCmdCommands,
            this.fpCmdBlacklist);
  }

  private void applyDefaults() {
    this.version = 4;
    this.fpCmdEnabled = true;
    this.scriptAllowFpCmd = false;
    this.scriptCommands = defaultScriptCommands();
    this.fpCmdCommands = defaultFpCmdCommands();
    this.fpCmdBlacklist = FpCmdBlacklist.EMPTY;
    this.triggers = List.of();
    this.policy =
        new ScriptCommandPolicy(
            this.fpCmdEnabled,
            this.scriptAllowFpCmd,
            this.scriptCommands,
            this.fpCmdCommands,
            this.fpCmdBlacklist);
  }

  private @NotNull List<ScriptTrigger> readTriggers(@NotNull YamlConfiguration yaml) {
    var section = yaml.getConfigurationSection("triggers");
    if (section == null) {
      return List.of();
    }
    ZoneId defaultZone;
    try {
      var configured = section.getString("timezone", "");
      defaultZone =
          configured == null || configured.isBlank() ? serverZone() : ZoneId.of(configured.trim());
    } catch (Exception e) {
      log.warning(FILE_NAME + ": triggers.timezone 无效，已回退到服务器时区: " + e.getMessage());
      defaultZone = serverZone();
    }

    var entries = section.getConfigurationSection("entries");
    if (entries == null) {
      return List.of();
    }
    var result = new ArrayList<ScriptTrigger>();
    for (var name : entries.getKeys(false)) {
      var raw = entries.getConfigurationSection(name);
      if (raw == null) {
        log.warning(FILE_NAME + ": triggers.entries." + name + " 必须是配置节，已忽略");
        continue;
      }
      var trigger = parseTrigger(name, raw, defaultZone);
      if (trigger != null) {
        result.add(trigger);
      }
    }
    return List.copyOf(result);
  }

  private static @NotNull ZoneId serverZone() {
    var timezone = TimeZone.getDefault();
    if (timezone instanceof java.util.SimpleTimeZone simple && simple.getID() != null) {
      try {
        return ZoneId.of(simple.getID());
      } catch (Exception ignored) {
        // fall through to system default
      }
    }
    try {
      return TimeZone.getDefault().toZoneId();
    } catch (Exception e) {
      return ZoneId.systemDefault();
    }
  }

  private @Nullable ScriptTrigger parseTrigger(
      @NotNull String name, @NotNull ConfigurationSection raw, @NotNull ZoneId defaultZone) {
    var script = raw.getString("script", "").trim();
    if (script.isEmpty()) {
      log.warning(FILE_NAME + ": triggers.entries." + name + " 缺少 script，已忽略");
      return null;
    }

    var cron = raw.getString("cron");
    if (cron != null && cron.isBlank()) {
      cron = null;
    }
    var intervalText = raw.getString("interval");
    if (intervalText != null && intervalText.isBlank()) {
      intervalText = null;
    }
    if (cron != null && intervalText != null) {
      log.warning(FILE_NAME + ": triggers.entries." + name + " 不能同时配置 cron 与 interval，已忽略");
      return null;
    }
    var event = raw.getString("event");
    if (event != null && !event.isBlank()) {
      event = event.trim().toLowerCase(Locale.ROOT);
    } else {
      event = null;
    }
    int kinds = (cron != null ? 1 : 0) + (intervalText != null ? 1 : 0) + (event != null ? 1 : 0);
    if (kinds != 1) {
      log.warning(FILE_NAME + ": triggers.entries." + name + " 必须且只能配置 cron、interval、event 之一，已忽略");
      return null;
    }
    if (event != null && !SUPPORTED_EVENTS.contains(event)) {
      log.warning(FILE_NAME + ": triggers.entries." + name + " 的 event 不支持: " + event + "，已忽略");
      return null;
    }
    if (cron != null) {
      try {
        CronExpression.parse(cron);
      } catch (IllegalArgumentException e) {
        log.warning(
            FILE_NAME + ": triggers.entries." + name + " 的 cron 无效: " + e.getMessage() + "，已忽略");
        return null;
      }
    }
    Duration interval = null;
    if (intervalText != null) {
      interval = parseDuration(intervalText);
      if (interval == null || interval.isZero() || interval.isNegative()) {
        log.warning(
            FILE_NAME + ": triggers.entries." + name + " 的 interval 无效: " + intervalText + "，已忽略");
        return null;
      }
    }
    Duration cooldown = Duration.ZERO;
    var cooldownText = raw.getString("cooldown");
    if (cooldownText != null && !cooldownText.isBlank()) {
      cooldown = parseDuration(cooldownText);
      if (cooldown == null || cooldown.isNegative()) {
        log.warning(
            FILE_NAME + ": triggers.entries." + name + " 的 cooldown 无效: " + cooldownText + "，已忽略");
        return null;
      }
    }

    ZoneId zone = defaultZone;
    var timezoneText = raw.getString("timezone");
    if (timezoneText != null && !timezoneText.isBlank()) {
      try {
        zone = ZoneId.of(timezoneText.trim());
      } catch (Exception e) {
        log.warning(
            FILE_NAME + ": triggers.entries." + name + " 的 timezone 无效: " + timezoneText + "，已忽略");
        return null;
      }
    }

    Double tpsBelow = null;
    if ("tps".equals(event)) {
      double configured = raw.getDouble("tps-below", 15.0D);
      if (!Double.isFinite(configured) || configured <= 0.0D) {
        log.warning(FILE_NAME + ": triggers.entries." + name + " 的 tps-below 必须大于 0，已忽略");
        return null;
      }
      tpsBelow = configured;
    }

    boolean allowOverlap = raw.getBoolean("allow-overlap", false);
    int maxConcurrent =
        allowOverlap ? Math.max(1, Math.min(64, raw.getInt("max-concurrent", 4))) : 1;
    return new ScriptTrigger(
        name,
        script,
        cron,
        interval,
        event,
        blankToNull(raw.getString("world")),
        blankToNull(raw.getString("fakeplayer")),
        blankToNull(raw.getString("creator")),
        blankToNull(raw.getString("message")),
        tpsBelow,
        blankToNull(raw.getString("scene")),
        zone,
        cooldown,
        allowOverlap,
        maxConcurrent);
  }

  private static @Nullable String blankToNull(@Nullable String value) {
    if (value == null) {
      return null;
    }
    var trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  static @Nullable Duration parseDuration(@NotNull String raw) {
    var text = raw.trim().toLowerCase(Locale.ROOT);
    if (text.isEmpty()) {
      return null;
    }
    try {
      long amount;
      String unit;
      if (text.endsWith("ms")) {
        unit = "ms";
        amount = Long.parseLong(text.substring(0, text.length() - 2).trim());
      } else {
        char suffix = text.charAt(text.length() - 1);
        if (!Character.isLetter(suffix)) {
          return null;
        }
        unit = String.valueOf(suffix);
        amount = Long.parseLong(text.substring(0, text.length() - 1).trim());
      }
      if (amount < 0) {
        return null;
      }
      return switch (unit) {
        case "ms" -> Duration.ofMillis(amount);
        case "t" -> Duration.ofMillis(amount * 50L);
        case "s" -> Duration.ofSeconds(amount);
        case "m" -> Duration.ofMinutes(amount);
        case "h" -> Duration.ofHours(amount);
        case "d" -> Duration.ofDays(amount);
        default -> null;
      };
    } catch (NumberFormatException | ArithmeticException e) {
      return null;
    }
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
