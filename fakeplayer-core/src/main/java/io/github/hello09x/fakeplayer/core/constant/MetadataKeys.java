package io.github.hello09x.fakeplayer.core.constant;

import com.google.common.collect.Iterables;
import io.github.hello09x.fakeplayer.core.Main;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface MetadataKeys {

  String SELECTION = "fakeplayer:selection";

  String REPLENISH = "fakeplayer:replenish";

  String REPLACE_TOOLS = "fakeplayer:replace_tools";

  String SPAWNED_AT = "fakeplayer:spawned_at";

  String AUTOFISH = "fakeplayer:autofish";

  String AUTOSLEEP = "fakeplayer:autosleep";

  String AUTO_EAT = "fakeplayer:auto_eat";

  static @Nullable Integer getSpawnedAt(@NotNull Player player) {
    var value = Iterables.getFirst(player.getMetadata(SPAWNED_AT), null);
    if (value == null) {
      return null;
    }
    return value.asInt();
  }

  /** 开关一个布尔标记。原先在 autofish/autosleep/replenish/replace-tools 管理器中各写一遍。 */
  static void setFlag(@NotNull Player player, @NotNull String key, boolean enabled) {
    if (enabled) {
      player.setMetadata(key, new FixedMetadataValue(Main.getInstance(), true));
    } else {
      player.removeMetadata(key, Main.getInstance());
    }
  }

  static boolean hasFlag(@NotNull Player player, @NotNull String key) {
    return player.hasMetadata(key);
  }
}
