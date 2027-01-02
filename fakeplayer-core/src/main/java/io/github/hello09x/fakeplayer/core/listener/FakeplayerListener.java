/*
 * Modified by yigemingzii, August 2026
 * - Applied spawning kick protection after lower-priority listeners
 */
package io.github.hello09x.fakeplayer.core.listener;

import static net.kyori.adventure.text.Component.*;
import static net.kyori.adventure.text.event.ClickEvent.runCommand;
import static net.kyori.adventure.text.format.NamedTextColor.*;
import static net.kyori.adventure.text.format.TextDecoration.UNDERLINED;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.http.HttpEventManager;
import io.github.hello09x.devtools.core.utils.ComponentUtils;
import io.github.hello09x.devtools.core.utils.MetadataUtils;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.config.PreventKicking;
import io.github.hello09x.fakeplayer.core.constant.MetadataKeys;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerProfileRepository;
import io.github.hello09x.fakeplayer.core.repository.UsedIdRepository;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.metadata.MetadataValue;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Singleton
public class FakeplayerListener implements Listener {

  private static final Logger log = Main.getInstance().getLogger();

  private final FakeplayerManager manager;
  private final UsedIdRepository usedIdRepository;
  private final FakeplayerProfileRepository profileRepository;
  private final FakeplayerConfig config;
  private final HttpEventManager events;

  @Inject
  public FakeplayerListener(
      FakeplayerManager manager,
      UsedIdRepository usedIdRepository,
      FakeplayerProfileRepository profileRepository,
      FakeplayerConfig config,
      HttpEventManager events) {
    this.manager = manager;
    this.usedIdRepository = usedIdRepository;
    this.profileRepository = profileRepository;
    this.config = config;
    this.events = events;
  }

  /** 拒绝真实玩家使用假人用过的 ID 登陆 */
  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOWEST)
  public void disallowUsedUUIDLogin(@NotNull PlayerLoginEvent event) {
    var player = event.getPlayer();
    if (player.hasMetadata(MetadataKeys.SPAWNED_AT)) {
      return;
    }

    if (usedIdRepository.contains(player.getUniqueId())
        || profileRepository.existsByUUID(player.getUniqueId())) {
      event.disallow(
          PlayerLoginEvent.Result.KICK_OTHER,
          textOfChildren(
              translatable("fakeplayer.listener.login.deny-used-uuid", RED),
              newline(),
              newline(),
              text("<<---- fakeplayer ---->>", GRAY)));
      log.info(
          "%s(%s) was disallowed to login because his UUID was used by [Fakeplayer]"
              .formatted(player.getName(), player.getUniqueId()));
    }
  }

  @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
  public void preventKicking(@NotNull PlayerKickEvent event) {
    var player = event.getPlayer();
    var spawnAt =
        MetadataUtils.find(Main.getInstance(), player, MetadataKeys.SPAWNED_AT, Integer.class)
            .map(MetadataValue::asInt)
            .orElse(null);
    var spawning = spawnAt != null && Bukkit.getCurrentTick() - spawnAt < 20;

    // isNotFake() 依赖在线状态，生成中的假人可能尚未被 Bukkit 标记为在线
    if (!spawning && manager.isNotFake(player)) {
      return;
    }

    var reason = ComponentUtils.toString(event.reason());
    if (reason.startsWith(FakeplayerManager.REMOVAL_REASON_PREFIX)) {
      return;
    }

    var mode = config.getPreventKicking();
    if (mode == PreventKicking.NEVER) {
      return;
    }
    if (matchesIgnoreReason(reason, config.getPreventKickingIgnoreReasons())) {
      event.setCancelled(true);
      log.fine(
          String.format(
              "Ignored kick of fake player '%s' due to configured reason keyword: %s",
              player.getName(), reason));
      return;
    }

    switch (mode) {
      case ON_SPAWNING -> {
        if (spawning) {
          event.setCancelled(true);
          log.warning(
              String.format(
                  "Canceled kicking fake player '%s' on spawning due to your configuration",
                  player.getName()));
        }
      }
      case ALWAYS -> {
        event.setCancelled(true);
        log.warning(
            String.format(
                "Canceled kicking fake player '%s' due to your configuration", player.getName()));
      }
    }
  }

  static boolean matchesIgnoreReason(@Nullable String reason, @Nullable List<String> keywords) {
    if (reason == null || reason.isEmpty() || keywords == null || keywords.isEmpty()) {
      return false;
    }
    var lower = reason.toLowerCase(Locale.ROOT);
    for (var keyword : keywords) {
      if (keyword == null) {
        continue;
      }
      var normalized = keyword.trim().toLowerCase(Locale.ROOT);
      if (!normalized.isEmpty() && lower.contains(normalized)) {
        return true;
      }
    }
    return false;
  }

  /** 死亡退出游戏 */
  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOWEST)
  public void kickOrNotifyOnDead(@NotNull PlayerDeathEvent event) {
    var player = event.getPlayer();
    if (manager.isNotFake(player)) {
      return;
    }
    // 已断开连接的假人说明移除流程已在进行中 (例如踢出引发的二次死亡事件), 不再重复处理
    if (!player.isConnected()) {
      return;
    }
    var deathMessage = event.deathMessage();
    events.publishDeath(
        player,
        manager.getCreatorName(player),
        deathMessage == null ? null : ComponentUtils.toString(deathMessage));
    if (!config.isKickOnDead()) {
      // 原版 doImmediateRespawn 由客户端自动发送重生包；假人没有客户端，需要服务端代为重生
      if (Boolean.TRUE.equals(player.getWorld().getGameRuleValue(GameRule.DO_IMMEDIATE_RESPAWN))) {
        Schedulers.entityLater(
            Main.getInstance(),
            player,
            1,
            () -> {
              if (player.isDead() && player.isOnline()) {
                manager.respawn(player);
              }
            });
        return;
      }
      var creator = manager.getCreator(player);
      if (creator != null) {
        creator.sendMessage(
            translatable(
                    "fakeplayer.listener.death.notify",
                    text(player.getName(), GOLD),
                    text("/fp respawn", DARK_GREEN, UNDERLINED)
                        .clickEvent(runCommand("/fp respawn " + player.getName())))
                .color(RED));
      }
      return;
    }

    // 有一些跨服同步插件会退出时同步生命值, 假人重新生成的时候同步为 0
    // 因此在死亡时将生命值设置恢复满血先
    Optional.ofNullable(player.getAttribute(Attribute.GENERIC_MAX_HEALTH))
        .map(AttributeInstance::getValue)
        .ifPresent(player::setHealth);
    // 取消事件后服务端不再广播死亡消息, 需要显示时由插件自己补发
    if (config.isDeathMessage()) {
      var message = event.deathMessage();
      if (message != null) {
        Bukkit.getServer().sendMessage(message);
      }
    }
    event.setCancelled(true);
    manager.remove(event.getPlayer().getName(), event.deathMessage());
  }

  /** 退出游戏掉落背包 */
  @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
  public void cleanup(@NotNull PlayerQuitEvent event) {
    var target = event.getPlayer();
    if (manager.isNotFake(target)) {
      return;
    }

    try {
      if (manager.getCreator(target) instanceof Player creator
          && manager.countByCreator(creator) == 1) {
        Schedulers.entityLater(
            Main.getInstance(), creator, 1, creator::updateCommands); // 需要下 1 tick 移除后才正确刷新
      }
    } finally {
      manager.cleanup(target);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST)
  public void onPluginDisable(@NotNull PluginDisableEvent event) {
    if (event.getPlugin() == Main.getInstance()) {
      Main.getInstance().shutdownResources();
    }
  }
}
