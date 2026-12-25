package io.github.hello09x.fakeplayer.core.manager;

import com.google.errorprone.annotations.CanIgnoreReturnValue;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.compat.profile.SkinCompat;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerSkinRepository;
import io.github.hello09x.fakeplayer.core.repository.model.FakePlayerSkin;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * @author tanyaofei
 * @since 2024/8/8
 */
@Singleton
public class FakeplayerSkinManager {

  private static final Logger log = Main.getInstance().getLogger();
  private final FakeplayerSkinRepository repository;
  private final FakeplayerConfig config;
  private final SkinCompat skinCompat = Platforms.skinCompat();

  @Inject
  public FakeplayerSkinManager(FakeplayerSkinRepository repository, FakeplayerConfig config) {
    this.repository = repository;
    this.config = config;
  }

  @CanIgnoreReturnValue
  public boolean rememberSkin(
      @NotNull CommandSender creator, @NotNull Player to, @NotNull OfflinePlayer from) {
    if (!(creator instanceof Player p)) {
      return false;
    }

    repository.insertOrUpdate(
        new FakePlayerSkin(to.getUniqueId(), p.getUniqueId(), from.getUniqueId()));
    return true;
  }

  public void useDefaultSkin(@NotNull CommandSender creator, @NotNull Player to) {
    var plugin = Main.getInstance();
    // 生成假人时本方法在实体线程被调用, JDBC 与 usercache 查找先放异步线程, 再回实体线程应用外观
    Schedulers.async(
        plugin,
        () -> {
          if (!(creator instanceof Player p)) {
            OfflinePlayer from =
                config.isDefaultOnlineSkin() ? this.skinCompat.findCached(to.getName()) : null;
            Schedulers.entity(
                plugin,
                to,
                () -> {
                  if (from != null) {
                    this.useOnlineSkinAsync(to, from);
                  }
                });
            return;
          }

          var skin = repository.selectByCreatorIdAndPlayerId(p.getUniqueId(), to.getUniqueId());
          OfflinePlayer target;
          boolean useSummoner;
          if (skin != null) {
            target = Bukkit.getOfflinePlayer(skin.targetId());
            useSummoner = false;
          } else if (config.isDefaultOnlineSkin()) {
            target = this.skinCompat.findCached(to.getName());
            useSummoner = false;
          } else {
            target = null;
            useSummoner = true;
          }
          Schedulers.entity(
              plugin,
              to,
              () -> {
                if (useSummoner) {
                  this.useSkin(to, p);
                } else if (target != null) {
                  this.useOnlineSkinAsync(to, target);
                }
              });
        });
  }

  @CanIgnoreReturnValue
  public boolean useSkin(@NotNull Player to, @NotNull OfflinePlayer from) {
    return this.skinCompat.apply(to, from);
  }

  @CanIgnoreReturnValue
  public @NotNull CompletableFuture<Boolean> useOnlineSkinAsync(
      @NotNull Player to, @NotNull OfflinePlayer from) {
    if (this.useSkin(to, from)) {
      return CompletableFuture.completedFuture(true);
    }

    // 缓存未命中, 异步补全档案后再在实体线程应用皮肤
    return this.skinCompat
        .completeAsync(from)
        // 回调内仅提交实体调度任务, 用非 Async 版省去一次 commonPool 线程跳转
        .thenCompose(
            success -> {
              if (!success) {
                log.warning(
                    "Failed to update online skin of fakeplayer %s, maybe not a real player"
                        .formatted(
                            Optional.ofNullable(from.getName())
                                .orElse(from.getUniqueId().toString())));
                return CompletableFuture.completedFuture(false);
              }
              return Schedulers.callEntity(
                  Main.getInstance(), to, () -> this.skinCompat.apply(to, from));
            });
  }
}
