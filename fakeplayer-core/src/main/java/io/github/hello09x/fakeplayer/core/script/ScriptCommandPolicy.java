package io.github.hello09x.fakeplayer.core.script;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable command allowlist shared by {@code .fpfunction} parsing and {@code /fp cmd}.
 *
 * <p>Rules are matched by command prefix (one or more whitespace-separated tokens) and the longest
 * matching prefix wins. Unknown commands are denied for scripts and allowed for {@code /fp cmd} to
 * preserve its previous behaviour.
 */
public final class ScriptCommandPolicy {

  private static final ScriptCommandPolicy DEFAULT =
      new ScriptCommandPolicy(true, false, Map.of(), Map.of());

  private final boolean fpCmdEnabled;
  private final boolean scriptAllowFpCmd;
  private final List<Rule> scriptRules;
  private final List<Rule> fpCmdRules;
  private final FpCmdBlacklist fpCmdBlacklist;

  public ScriptCommandPolicy(
      boolean fpCmdEnabled,
      boolean scriptAllowFpCmd,
      @NotNull Map<String, Boolean> scriptCommands,
      @NotNull Map<String, Boolean> fpCmdCommands) {
    this(fpCmdEnabled, scriptAllowFpCmd, scriptCommands, fpCmdCommands, FpCmdBlacklist.EMPTY);
  }

  public ScriptCommandPolicy(
      boolean fpCmdEnabled,
      boolean scriptAllowFpCmd,
      @NotNull Map<String, Boolean> scriptCommands,
      @NotNull Map<String, Boolean> fpCmdCommands,
      @Nullable FpCmdBlacklist fpCmdBlacklist) {
    this.fpCmdEnabled = fpCmdEnabled;
    this.scriptAllowFpCmd = scriptAllowFpCmd;
    this.scriptRules = compile(scriptCommands);
    this.fpCmdRules = compile(fpCmdCommands);
    this.fpCmdBlacklist = fpCmdBlacklist == null ? FpCmdBlacklist.EMPTY : fpCmdBlacklist;
  }

  public static @NotNull ScriptCommandPolicy defaults() {
    return DEFAULT;
  }

  public boolean isFpCmdEnabled() {
    return fpCmdEnabled;
  }

  public boolean isScriptAllowFpCmd() {
    return scriptAllowFpCmd;
  }

  /**
   * Checks a whole line of a {@code .fpfunction} file (without {@code sleep}, which is handled by
   * the parser).
   *
   * <p>{@code fp}/{@code fakeplayer} are always allowed except {@code fp cmd}/{@code fakeplayer
   * cmd}, which depend on {@code script-allow-fp-cmd}, {@code fp-cmd-enabled}, the target command's
   * {@code fp-cmd-commands} rule and {@code fp-cmd-blacklist}.
   */
  public boolean isScriptLineAllowed(@Nullable String commandLine) {
    return isScriptLineAllowed(null, commandLine);
  }

  /** sender 为 null 的解析期预检只应用无权限组条件的黑名单规则, 带组条件的规则由运行时与 /fp cmd 按真实 sender 校验。 */
  public boolean isScriptLineAllowed(@Nullable CommandSender sender, @Nullable String commandLine) {
    var tokens = tokenize(commandLine);
    if (tokens.isEmpty()) {
      return false;
    }
    if (isFakeplayerRoot(tokens.get(0))) {
      if (tokens.size() >= 2 && tokens.get(1).equals("cmd")) {
        if (!fpCmdEnabled || !scriptAllowFpCmd) {
          return false;
        }
        if (tokens.size() > 2 && fpCmdBlacklist.isFakePlayerBannedLower(sender, tokens.get(2))) {
          return false;
        }
        if (tokens.size() <= 3) {
          // Missing target command: let /fp cmd report its normal syntax error.
          return true;
        }
        var targetTokens = tokens.subList(3, tokens.size());
        if (fpCmdBlacklist.isCommandBannedFor(sender, tokens.get(2), targetTokens)) {
          return false;
        }
        return isAllowed(targetTokens, fpCmdRules, true);
      }
      return true;
    }
    return isAllowed(tokens, scriptRules, false);
  }

  /** Checks a command that is about to be executed by a fake player through {@code /fp cmd}. */
  public boolean isFpCmdAllowed(@Nullable String commandLine) {
    var tokens = tokenize(commandLine);
    return !tokens.isEmpty() && isAllowed(tokens, fpCmdRules, true);
  }

  /** 假人本身是否被 fp-cmd-blacklist.fakeplayers 禁止作为 /fp cmd 目标。 */
  public boolean isFpCmdFakePlayerBlacklisted(
      @Nullable CommandSender sender, @Nullable String fakeName) {
    return fpCmdBlacklist.isFakePlayerBanned(sender, fakeName);
  }

  /** 是否命中 fp-cmd-blacklist.rules 中针对该假人的命令前缀。 */
  public boolean isFpCmdBlacklisted(
      @Nullable CommandSender sender, @Nullable String fakeName, @Nullable String commandLine) {
    return fpCmdBlacklist.isCommandBanned(sender, fakeName, commandLine);
  }

  private static boolean isAllowed(
      @NotNull List<String> tokens, @NotNull List<Rule> rules, boolean defaultAllowed) {
    for (var rule : rules) {
      if (startsWith(tokens, rule.tokens())) {
        return rule.allowed();
      }
    }
    return defaultAllowed;
  }

  private static boolean startsWith(@NotNull List<String> tokens, @NotNull List<String> prefix) {
    if (prefix.size() > tokens.size()) {
      return false;
    }
    for (int i = 0; i < prefix.size(); i++) {
      if (!tokens.get(i).equals(prefix.get(i))) {
        return false;
      }
    }
    return true;
  }

  static @NotNull List<String> tokenize(@Nullable String commandLine) {
    if (commandLine == null) {
      return List.of();
    }
    var text = commandLine.trim();
    if (text.startsWith("/")) {
      text = text.substring(1).trim();
    }
    if (text.isEmpty()) {
      return List.of();
    }
    var parts = text.split("\\s+");
    var tokens = new ArrayList<String>(parts.length);
    for (int i = 0; i < parts.length; i++) {
      var token = parts[i].toLowerCase(Locale.ROOT);
      if (i == 0 && token.startsWith("minecraft:")) {
        token = token.substring("minecraft:".length());
      }
      if (!token.isEmpty()) {
        tokens.add(token);
      }
    }
    return List.copyOf(tokens);
  }

  private static boolean isFakeplayerRoot(@NotNull String root) {
    return root.equals("fp") || root.equals("fakeplayer");
  }

  private static @NotNull List<Rule> compile(@NotNull Map<String, Boolean> source) {
    // Normalize duplicate keys (case/namespace) while preserving insertion order; the last value
    // wins.
    var normalized = new LinkedHashMap<String, Boolean>();
    for (var entry : source.entrySet()) {
      var tokens = tokenize(entry.getKey());
      if (tokens.isEmpty()) {
        continue;
      }
      normalized.put(String.join(" ", tokens), Boolean.TRUE.equals(entry.getValue()));
    }
    var rules = new ArrayList<Rule>(normalized.size());
    for (var entry : normalized.entrySet()) {
      rules.add(new Rule(tokenize(entry.getKey()), entry.getValue()));
    }
    rules.sort((left, right) -> Integer.compare(right.tokens().size(), left.tokens().size()));
    return List.copyOf(rules);
  }

  private record Rule(@NotNull List<String> tokens, boolean allowed) {}
}
