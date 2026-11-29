package io.github.hello09x.fakeplayer.core.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class Commands {

  public static List<String> formatCommands(
      @Nullable OfflinePlayer player,
      @NotNull List<String> commands,
      @NotNull String @NotNull ... pa) {
    if ((pa.length & 1) != 0) {
      throw new IllegalArgumentException("parameter 'pa' should be paired");
    }

    var args = new HashMap<String, String>(pa.length / 2, 1.0F);
    for (int i = 0; i < pa.length; i += 2) {
      args.put(pa[i], pa[i + 1]);
    }

    var ret = new ArrayList<String>(commands.size());
    for (var cmd : commands) {
      cmd = cmd.trim();
      if (cmd.startsWith("/")) {
        if (cmd.length() < 2) {
          continue;
        }
        cmd = cmd.substring(1);
      }

      if (!args.isEmpty()) {
        for (var entry : args.entrySet()) {
          var value = entry.getValue();
          if (value == null) {
            // 占位符变量值为空时跳过替换, 避免 String.replace 抛 NPE
            continue;
          }
          cmd = cmd.replace(entry.getKey(), value);
        }
      }

      // 支持 PlaceholderAPI 占位符, 上下文是假人自己; 未安装 PAPI 时保持原样
      if (player != null && Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
        cmd = PlaceholderAPI.setPlaceholders(player, cmd);
      }

      if (cmd.isBlank()) {
        continue;
      }
      ret.add(cmd);
    }
    return ret;
  }
}
