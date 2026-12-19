package io.github.hello09x.fakeplayer.core.script;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

  public ScriptCommandPolicy(
      boolean fpCmdEnabled,
      boolean scriptAllowFpCmd,
      @NotNull Map<String, Boolean> scriptCommands,
      @NotNull Map<String, Boolean> fpCmdCommands) {
    this.fpCmdEnabled = fpCmdEnabled;
    this.scriptAllowFpCmd = scriptAllowFpCmd;
    this.scriptRules = compile(scriptCommands);
    this.fpCmdRules = compile(fpCmdCommands);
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
   * cmd}, which depend on {@code script-allow-fp-cmd}, {@code fp-cmd-enabled} and the target
   * command's {@code fp-cmd-commands} rule.
   */
  public boolean isScriptLineAllowed(@Nullable String commandLine) {
    var tokens = tokenize(commandLine);
    if (tokens.isEmpty()) {
      return false;
    }
    if (isFakeplayerRoot(tokens.get(0))) {
      if (tokens.size() >= 2 && tokens.get(1).equals("cmd")) {
        if (!fpCmdEnabled || !scriptAllowFpCmd) {
          return false;
        }
        if (tokens.size() <= 3) {
          // Missing target command: let /fp cmd report its normal syntax error.
          return true;
        }
        return isAllowed(tokens.subList(3, tokens.size()), fpCmdRules, true);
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
