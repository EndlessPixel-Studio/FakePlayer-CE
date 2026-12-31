package io.github.hello09x.fakeplayer.core.script;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 编译后的 /fp cmd 黑名单, 保证配置重载后在各调用线程读到的都是不可变快照。 */
public final class FpCmdBlacklist {

  private static final String PERM_PREFIX = "perm:";
  public static final String DEFAULT_GROUP_PERMISSION_PREFIX = "group.";
  public static final FpCmdBlacklist EMPTY =
      new FpCmdBlacklist(
          DEFAULT_GROUP_PERMISSION_PREFIX, List.of(), List.of(), List.of(), List.of());

  private final GroupScope globalScope;
  private final List<PlayerRule> playerRules;
  private final List<CommandRule> rules;
  private final boolean empty;

  public FpCmdBlacklist(
      @Nullable String permissionPrefix,
      @NotNull Collection<String> onlyGroups,
      @NotNull Collection<String> exceptGroups,
      @NotNull List<PlayerBan> fakePlayerBans,
      @NotNull List<CommandBan> commandBans) {
    var prefix =
        permissionPrefix == null || permissionPrefix.isBlank()
            ? DEFAULT_GROUP_PERMISSION_PREFIX
            : permissionPrefix.trim();
    this.globalScope = GroupScope.compile(onlyGroups, exceptGroups, prefix);

    var playerRules = new ArrayList<PlayerRule>(fakePlayerBans.size());
    for (var ban : fakePlayerBans) {
      if (ban == null || ban.pattern() == null) {
        continue;
      }
      var matcher = NameMatcher.compile(ban.pattern());
      if (matcher != null) {
        playerRules.add(
            new PlayerRule(
                matcher, GroupScope.compile(ban.onlyGroups(), ban.exceptGroups(), prefix)));
      }
    }

    var commandRules = new ArrayList<CommandRule>(commandBans.size());
    for (var ban : commandBans) {
      if (ban == null || ban.pattern() == null || ban.commands() == null) {
        continue;
      }
      var matcher = NameMatcher.compile(ban.pattern());
      if (matcher == null) {
        continue;
      }
      var prefixes = new ArrayList<List<String>>(ban.commands().size());
      for (var command : ban.commands()) {
        var tokens = ScriptCommandPolicy.tokenize(command);
        if (!tokens.isEmpty()) {
          prefixes.add(tokens);
        }
      }
      if (!prefixes.isEmpty()) {
        commandRules.add(
            new CommandRule(
                matcher,
                List.copyOf(prefixes),
                GroupScope.compile(ban.onlyGroups(), ban.exceptGroups(), prefix)));
      }
    }

    this.playerRules = List.copyOf(playerRules);
    this.rules = List.copyOf(commandRules);
    this.empty = this.playerRules.isEmpty() && this.rules.isEmpty();
  }

  public boolean isEmpty() {
    return empty;
  }

  /** 该调用者是否被禁止用 /fp cmd 调用此假人; sender 为 null 时只匹配无组限制的全局/局部规则。 */
  public boolean isFakePlayerBanned(@Nullable CommandSender sender, @Nullable String fakeName) {
    if (empty || fakeName == null || playerRules.isEmpty() || !globalScope.appliesTo(sender)) {
      return false;
    }
    return isFakePlayerBannedLower(sender, fakeName.toLowerCase(Locale.ROOT));
  }

  /** 该调用者用此假人执行命令是否命中命令前缀黑名单; 不含 fakeplayers 整体黑名单。 */
  public boolean isCommandBanned(
      @Nullable CommandSender sender, @Nullable String fakeName, @Nullable String commandLine) {
    if (empty || fakeName == null || rules.isEmpty()) {
      return false;
    }
    return isCommandBannedFor(
        sender, fakeName.toLowerCase(Locale.ROOT), ScriptCommandPolicy.tokenize(commandLine));
  }

  boolean isFakePlayerBannedLower(@Nullable CommandSender sender, @NotNull String lowerName) {
    if (!globalScope.appliesTo(sender)) {
      return false;
    }
    for (var rule : playerRules) {
      if (rule.matcher().matches(lowerName) && rule.scope().appliesTo(sender)) {
        return true;
      }
    }
    return false;
  }

  boolean isCommandBannedFor(
      @Nullable CommandSender sender,
      @NotNull String lowerName,
      @NotNull List<String> commandTokens) {
    if (rules.isEmpty() || commandTokens.isEmpty() || !globalScope.appliesTo(sender)) {
      return false;
    }
    for (var rule : rules) {
      if (!rule.matches(lowerName, commandTokens) || !rule.scope().appliesTo(sender)) {
        continue;
      }
      return true;
    }
    return false;
  }

  public record PlayerBan(
      @NotNull String pattern,
      @NotNull List<String> onlyGroups,
      @NotNull List<String> exceptGroups) {}

  public record CommandBan(
      @NotNull String pattern,
      @NotNull List<String> commands,
      @NotNull List<String> onlyGroups,
      @NotNull List<String> exceptGroups) {}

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

  private record GroupScope(
      @NotNull Set<String> onlyPermissions, @NotNull Set<String> exceptPermissions) {

    static GroupScope compile(
        Collection<String> onlyGroups, Collection<String> exceptGroups, String prefix) {
      return new GroupScope(toPermissions(onlyGroups, prefix), toPermissions(exceptGroups, prefix));
    }

    boolean appliesTo(@Nullable CommandSender sender) {
      if (onlyPermissions.isEmpty() && exceptPermissions.isEmpty()) {
        return true;
      }
      // 没有 sender 时无法判断权限组, 跳过这类条件规则, 由运行时按真实 sender 校验
      if (sender == null) {
        return false;
      }
      for (var permission : exceptPermissions) {
        if (sender.hasPermission(permission)) {
          return false;
        }
      }
      if (onlyPermissions.isEmpty()) {
        return true;
      }
      for (var permission : onlyPermissions) {
        if (sender.hasPermission(permission)) {
          return true;
        }
      }
      return false;
    }

    private static Set<String> toPermissions(Collection<String> groups, String prefix) {
      var result = new LinkedHashSet<String>();
      if (groups == null) {
        return Set.of();
      }
      for (var raw : groups) {
        if (raw == null || raw.isBlank()) {
          continue;
        }
        var entry = raw.trim();
        String node;
        if (entry.regionMatches(true, 0, PERM_PREFIX, 0, PERM_PREFIX.length())) {
          node = entry.substring(PERM_PREFIX.length()).trim();
          if (node.isEmpty()) {
            continue;
          }
        } else {
          node = prefix + entry;
        }
        result.add(node.toLowerCase(Locale.ROOT));
      }
      return Set.copyOf(result);
    }
  }

  private record NameMatcher(@Nullable String exactName, @Nullable Pattern pattern) {

    static @Nullable NameMatcher compile(String raw) {
      var trimmed = raw.trim();
      if (trimmed.isEmpty()) {
        return null;
      }
      if (trimmed.indexOf('*') >= 0 || trimmed.indexOf('?') >= 0) {
        return new NameMatcher(null, compileGlob(trimmed));
      }
      return new NameMatcher(trimmed.toLowerCase(Locale.ROOT), null);
    }

    boolean matches(String lowerName) {
      if (exactName != null) {
        return exactName.equals(lowerName);
      }
      return pattern.matcher(lowerName).matches();
    }
  }

  private record PlayerRule(NameMatcher matcher, GroupScope scope) {}

  private record CommandRule(NameMatcher matcher, List<List<String>> prefixes, GroupScope scope) {

    boolean matches(String lowerName, List<String> commandTokens) {
      if (!matcher.matches(lowerName)) {
        return false;
      }
      for (var prefix : prefixes) {
        if (hasPrefix(commandTokens, prefix)) {
          return true;
        }
      }
      return false;
    }
  }
}
