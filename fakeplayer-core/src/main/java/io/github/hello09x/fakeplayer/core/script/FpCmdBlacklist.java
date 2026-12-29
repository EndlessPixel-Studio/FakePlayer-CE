package io.github.hello09x.fakeplayer.core.script;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 编译后的 /fp cmd 黑名单, 保证配置重载后在各调用线程读到的都是不可变快照。 */
public final class FpCmdBlacklist {

  public static final FpCmdBlacklist EMPTY = new FpCmdBlacklist(List.of(), Map.of());

  private final Set<String> exactFakePlayers;
  private final List<Pattern> fakePlayerPatterns;
  private final List<Rule> rules;
  private final boolean empty;

  public FpCmdBlacklist(
      @NotNull Collection<String> fakePlayers, @NotNull Map<String, List<String>> rules) {
    var exact = new HashSet<String>();
    var patterns = new ArrayList<Pattern>();
    for (var raw : fakePlayers) {
      if (raw == null || raw.isBlank()) {
        continue;
      }
      var pattern = raw.trim();
      if (isWildcard(pattern)) {
        patterns.add(compileGlob(pattern));
      } else {
        exact.add(pattern.toLowerCase(Locale.ROOT));
      }
    }

    var compiledRules = new ArrayList<Rule>(rules.size());
    for (var entry : rules.entrySet()) {
      var rawKey = entry.getKey();
      if (rawKey == null || rawKey.isBlank() || entry.getValue() == null) {
        continue;
      }
      var key = rawKey.trim();
      var prefixes = new ArrayList<List<String>>(entry.getValue().size());
      for (var command : entry.getValue()) {
        var tokens = ScriptCommandPolicy.tokenize(command);
        if (!tokens.isEmpty()) {
          prefixes.add(tokens);
        }
      }
      if (prefixes.isEmpty()) {
        continue;
      }
      if (isWildcard(key)) {
        compiledRules.add(new Rule(null, compileGlob(key), List.copyOf(prefixes)));
      } else {
        compiledRules.add(new Rule(key.toLowerCase(Locale.ROOT), null, List.copyOf(prefixes)));
      }
    }

    this.exactFakePlayers = Set.copyOf(exact);
    this.fakePlayerPatterns = List.copyOf(patterns);
    this.rules = List.copyOf(compiledRules);
    this.empty =
        this.exactFakePlayers.isEmpty()
            && this.fakePlayerPatterns.isEmpty()
            && this.rules.isEmpty();
  }

  public boolean isEmpty() {
    return empty;
  }

  /** 该假人是否被完全禁止作为 /fp cmd 的执行者。 */
  public boolean isFakePlayerBanned(@Nullable String fakeName) {
    if (empty || fakeName == null) {
      return false;
    }
    return isFakePlayerBannedLower(fakeName.toLowerCase(Locale.ROOT));
  }

  /** 该假人是否被规则禁止执行这条命令; 不含 fakeplayers 整体黑名单。 */
  public boolean isCommandBanned(@Nullable String fakeName, @Nullable String commandLine) {
    if (empty || fakeName == null || rules.isEmpty()) {
      return false;
    }
    return isCommandBannedFor(
        fakeName.toLowerCase(Locale.ROOT), ScriptCommandPolicy.tokenize(commandLine));
  }

  boolean isFakePlayerBannedLower(@NotNull String lowerName) {
    if (exactFakePlayers.contains(lowerName)) {
      return true;
    }
    for (var pattern : fakePlayerPatterns) {
      if (pattern.matcher(lowerName).matches()) {
        return true;
      }
    }
    return false;
  }

  boolean isCommandBannedFor(@NotNull String lowerName, @NotNull List<String> commandTokens) {
    if (rules.isEmpty() || commandTokens.isEmpty()) {
      return false;
    }
    for (var rule : rules) {
      if (!rule.matchesName(lowerName)) {
        continue;
      }
      for (var prefix : rule.prefixes()) {
        if (hasPrefix(commandTokens, prefix)) {
          return true;
        }
      }
    }
    return false;
  }

  private static boolean hasPrefix(@NotNull List<String> tokens, @NotNull List<String> prefix) {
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

  private static boolean isWildcard(String pattern) {
    return pattern.indexOf('*') >= 0 || pattern.indexOf('?') >= 0;
  }

  private static Pattern compileGlob(String glob) {
    var regex = new StringBuilder(glob.length() + 16);
    var literal = new StringBuilder();
    for (int i = 0; i < glob.length(); i++) {
      char c = glob.charAt(i);
      if (c == '*' || c == '?') {
        flushLiteral(regex, literal);
        regex.append(c == '*' ? ".*" : ".");
      } else {
        literal.append(c);
      }
    }
    flushLiteral(regex, literal);
    return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
  }

  private static void flushLiteral(StringBuilder regex, StringBuilder literal) {
    if (!literal.isEmpty()) {
      regex.append(Pattern.quote(literal.toString()));
      literal.setLength(0);
    }
  }

  private record Rule(
      @Nullable String exactName, @Nullable Pattern pattern, @NotNull List<List<String>> prefixes) {

    boolean matchesName(String lowerName) {
      if (exactName != null) {
        return exactName.equals(lowerName);
      }
      return pattern.matcher(lowerName).matches();
    }
  }
}
