package io.github.hello09x.fakeplayer.core.manager;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.compat.luckperms.LuckPermsHook;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 按 LuckPerms 分组把假人放进主计分板队伍，以控制 TAB 排序和组前缀。 */
@Singleton
public class FakeplayerTabTeamManager {

  private final FakeplayerConfig config;
  private final FakeplayerManager manager;
  private final LuckPermsHook luckPerms;
  private final Map<UUID, String> assignedTeams = new ConcurrentHashMap<>();
  private final Map<UUID, String> assignedNames = new ConcurrentHashMap<>();

  @Inject
  public FakeplayerTabTeamManager(FakeplayerConfig config, FakeplayerManager manager) {
    this.config = config;
    this.manager = manager;
    this.luckPerms = new LuckPermsHook();
  }

  public void assign(@NotNull Player fake) {
    assign(fake.getName(), fake.getUniqueId());
  }

  public void assign(@NotNull String name, @NotNull UUID uuid) {
    if (!config.isTabSortEnabled()) {
      return;
    }
    Schedulers.global(Main.getInstance(), () -> assignNow(name, uuid));
  }

  public void unassign(@NotNull Player fake) {
    unassign(fake.getName(), fake.getUniqueId());
  }

  public void unassign(@NotNull String name, @NotNull UUID uuid) {
    if (!config.isTabSortEnabled()) {
      return;
    }
    Schedulers.global(Main.getInstance(), () -> unassignNow(uuid, name));
  }

  public void rebuild() {
    if (!config.isTabSortEnabled()) {
      clear();
      return;
    }
    Schedulers.global(
        Main.getInstance(),
        () -> {
          clearNow();
          for (var fake : manager.getAll()) {
            assignNow(fake.getName(), fake.getUniqueId());
          }
          // packet-only 假人不在 FakeplayerManager 里, 重建时也要重新分队;
          // 通过 Main 获取是为了避开与本类的构造期循环依赖
          var packetManager = Main.getInstance().getPacketFakeplayerManager();
          if (packetManager != null) {
            for (var fake : packetManager.getAll()) {
              assignNow(fake.name(), fake.uuid());
            }
          }
        });
  }

  public void clear() {
    Schedulers.global(Main.getInstance(), this::clearNow);
  }

  private void assignNow(@NotNull String name, @NotNull UUID uuid) {
    var board = Bukkit.getScoreboardManager();
    if (board == null) {
      return;
    }
    var scoreboard = board.getMainScoreboard();
    var group = luckPerms.primaryGroup(uuid);
    if (group == null || group.isBlank()) {
      group = config.getTabSortDefaultGroup();
    }
    if (group == null || group.isBlank()) {
      group = "default";
    }

    var order = luckPerms.order(group);
    var teamName = teamName(order, group);
    var previous = assignedTeams.get(uuid);
    if (previous != null && !previous.equals(teamName)) {
      removeFromTeam(scoreboard, previous, name);
    }

    var team = scoreboard.getTeam(teamName);
    if (team == null) {
      team = scoreboard.registerNewTeam(teamName);
    }
    if (config.isTabSortShowGroupPrefix()) {
      setSafe(team, true, luckPerms.prefix(group));
      setSafe(team, false, luckPerms.suffix(group));
    } else {
      team.setPrefix("");
      team.setSuffix("");
    }
    team.addEntry(name);
    assignedTeams.put(uuid, teamName);
    assignedNames.put(uuid, name);
  }

  private void unassignNow(@NotNull UUID uuid, @NotNull String name) {
    var teamName = assignedTeams.remove(uuid);
    assignedNames.remove(uuid);
    var scoreboard = Bukkit.getScoreboardManager();
    if (teamName == null || scoreboard == null) {
      return;
    }
    removeFromTeam(scoreboard.getMainScoreboard(), teamName, name);
  }

  private void clearNow() {
    var scoreboard = Bukkit.getScoreboardManager();
    if (scoreboard != null) {
      var board = scoreboard.getMainScoreboard();
      for (var entry : assignedTeams.entrySet()) {
        removeFromTeam(board, entry.getValue(), assignedNames.get(entry.getKey()));
      }
    }
    assignedTeams.clear();
    assignedNames.clear();
  }

  private static void removeFromTeam(
      @NotNull Scoreboard board, @NotNull String teamName, @Nullable String name) {
    if (name == null) {
      return;
    }
    var team = board.getTeam(teamName);
    if (team == null) {
      return;
    }
    team.removeEntry(name);
    if (team.getEntries().isEmpty() && teamName.startsWith("fp")) {
      try {
        team.unregister();
      } catch (IllegalArgumentException ignored) {
        // 其他插件可能已经移除该队伍
      }
    }
  }

  private static void setSafe(@NotNull Team team, boolean prefix, @Nullable String value) {
    var text = value == null ? "" : ChatColor.translateAlternateColorCodes('&', value);
    if (text.length() > 64) {
      text = text.substring(0, 64);
    }
    if (prefix) {
      team.setPrefix(text);
    } else {
      team.setSuffix(text);
    }
  }

  static @NotNull String teamName(int order, @NotNull String group) {
    var clean = group.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
    if (clean.isBlank()) {
      clean = "default";
    }
    var rank = String.format(Locale.ROOT, "%03d", Math.max(0, Math.min(999, order)));
    var prefix = "fp" + rank + "_";
    if (prefix.length() + clean.length() <= 16) {
      return prefix + clean;
    }
    // 队伍名最长 16 字符, 超长组名如果直接截断会让共享前缀的组 (如 administrator /
    // administration) 撞进同一个队伍, 导致前缀和排序混在一起; 保留可读前缀并追加稳定的
    // 4 位哈希后缀, 既满足长度限制也区分不同组。
    var suffixBudget = 16 - prefix.length();
    var hash = String.format(Locale.ROOT, "%04x", clean.hashCode() & 0xffff);
    var readableBudget = Math.max(0, suffixBudget - hash.length() - 1);
    var readable = clean.substring(0, Math.min(clean.length(), readableBudget));
    return readable.isEmpty() ? prefix + hash : prefix + readable + "_" + hash;
  }
}
