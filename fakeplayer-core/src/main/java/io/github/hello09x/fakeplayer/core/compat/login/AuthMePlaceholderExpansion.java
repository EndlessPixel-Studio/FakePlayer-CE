package io.github.hello09x.fakeplayer.core.compat.login;

import io.github.hello09x.fakeplayer.core.Main;
import java.util.Locale;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 补回 AuthMe 6 不再内置的常用占位符, 默认关闭以免与其他占位符扩展冲突。 */
public final class AuthMePlaceholderExpansion extends PlaceholderExpansion {

  private final AuthMeCompat authMe;

  public AuthMePlaceholderExpansion(@NotNull AuthMeCompat authMe) {
    this.authMe = authMe;
  }

  @Override
  public @NotNull String getIdentifier() {
    return "authme";
  }

  @Override
  public @NotNull String getAuthor() {
    return "EndlessPixel-Studio";
  }

  @Override
  public @NotNull String getVersion() {
    return Main.getInstance().getPluginMeta().getVersion();
  }

  @Override
  public boolean persist() {
    return true;
  }

  @Override
  public @Nullable String onPlaceholderRequest(@Nullable Player player, @NotNull String params) {
    if (player == null) {
      return null;
    }
    return switch (params.toLowerCase(Locale.ROOT)) {
      case "isloggedin" -> String.valueOf(authMe.isAuthenticated(player));
      case "isregistered" -> String.valueOf(authMe.isRegistered(player.getName()));
      default -> null;
    };
  }
}
