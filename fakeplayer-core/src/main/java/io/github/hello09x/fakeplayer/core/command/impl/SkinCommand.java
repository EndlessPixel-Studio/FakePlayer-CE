package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;
import static net.kyori.adventure.text.format.NamedTextColor.RED;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.compat.skin.SkinsRestorerCompat;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerSkinManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

@Singleton
public class SkinCommand extends AbstractCommand {

  /** 冷却到期时间戳 (毫秒), 只在执行命令时检查, 不需要每 tick 空转清理 */
  private final Map<CommandSender, Long> spamUntil = new ConcurrentHashMap<>();

  private final AtomicLong lastSpamPruneAt = new AtomicLong();

  private static final long SPAM_COOLDOWN_MILLIS = 1200L * 50L;
  private static final long SPAM_PRUNE_INTERVAL_MILLIS = 30_000L;

  private final FakeplayerSkinManager manager;

  @Inject
  public SkinCommand(FakeplayerSkinManager manager) {
    this.manager = manager;
  }

  /** 复制皮肤 */
  public void skin(@NotNull CommandSender sender, @NotNull CommandArguments args)
      throws WrapperCommandSyntaxException {
    var fake = getFakeplayer(sender, args);
    var player = Objects.requireNonNull((OfflinePlayer) args.get("player"));

    // 装有 SkinsRestorer 时优先用它: 可按正版玩家名解析皮肤并持久化到其存储
    var compat = SkinsRestorerCompat.get();
    if (compat != null && player.getName() != null) {
      this.applyWithSkinsRestorer(sender, fake, player, compat);
      return;
    }

    if (manager.useSkin(fake, player)) {
      manager.rememberSkin(sender, fake, player);
      return;
    }

    // 限制请求数, 防止 mojang api 限流 (原子检查+标记, Folia 并发命令不会同时穿透)
    if (!this.tryAcquireCooldown(sender)) {
      LangUtils.send(
          sender, translatable("fakeplayer.command.skin.error.too-many-operations", RED));
      return;
    }

    var targetName = player.getName() != null ? player.getName() : player.getUniqueId().toString();
    var plugin = Main.getInstance();
    this.manager
        .useOnlineSkinAsync(fake, player)
        .whenComplete(
            (success, error) -> {
              var ok = error == null && Boolean.TRUE.equals(success);
              if (ok) {
                // rememberSkin 走 JDBC, 放到异步线程执行, 不占用实体线程
                Schedulers.async(plugin, () -> manager.rememberSkin(sender, fake, player));
              }
              // 结果必须回给命令发起者而非假人本身, 失败/异常也要给出提示
              Schedulers.runFor(
                  plugin,
                  sender,
                  () -> {
                    if (ok) {
                      LangUtils.send(
                          sender,
                          translatable("fakeplayer.command.skin.success", GRAY, text(targetName)));
                    } else {
                      LangUtils.send(
                          sender,
                          translatable(
                              "fakeplayer.command.skin.error.not-found", RED, text(targetName)));
                    }
                  });
            });
  }

  /** SkinsRestorer 路径: 异步解析并持久化, 再在实体线程应用外观 */
  private void applyWithSkinsRestorer(
      @NotNull CommandSender sender,
      @NotNull Player fake,
      @NotNull OfflinePlayer from,
      @NotNull SkinsRestorerCompat compat) {
    // 与兜底路径共用冷却, 避免频繁触发网络请求
    if (!this.tryAcquireCooldown(sender)) {
      LangUtils.send(
          sender, translatable("fakeplayer.command.skin.error.too-many-operations", RED));
      return;
    }

    var name = from.getName();
    var plugin = Main.getInstance();
    Schedulers.async(
        plugin,
        () -> {
          var result = compat.resolve(name);
          if (result == null) {
            Schedulers.runFor(
                plugin,
                sender,
                () ->
                    LangUtils.send(
                        sender,
                        translatable("fakeplayer.command.skin.error.not-found", RED, text(name))));
            return;
          }

          compat.save(fake.getUniqueId(), result.identifier());
          manager.rememberSkin(sender, fake, from);

          Schedulers.entity(plugin, fake, () -> compat.apply(fake, result.property()));
          Schedulers.runFor(
              plugin,
              sender,
              () ->
                  LangUtils.send(
                      sender, translatable("fakeplayer.command.skin.success", GRAY, text(name))));
        });
  }

  /** 原子检查并写入冷却; 过期条目按 30s 节流清理, 避免每次执行命令全表扫多遍。 */
  private boolean tryAcquireCooldown(@NotNull CommandSender sender) {
    if (sender.isOp()) {
      return true;
    }
    var now = System.currentTimeMillis();
    var lastPrune = this.lastSpamPruneAt.get();
    if (now - lastPrune > SPAM_PRUNE_INTERVAL_MILLIS
        && this.lastSpamPruneAt.compareAndSet(lastPrune, now)) {
      this.spamUntil.entrySet().removeIf(entry -> entry.getValue() <= now);
    }
    var acquired = new AtomicBoolean();
    this.spamUntil.compute(
        sender,
        (key, until) -> {
          if (until != null && until > now) {
            return until;
          }
          acquired.set(true);
          return now + SPAM_COOLDOWN_MILLIS;
        });
    return acquired.get();
  }
}
