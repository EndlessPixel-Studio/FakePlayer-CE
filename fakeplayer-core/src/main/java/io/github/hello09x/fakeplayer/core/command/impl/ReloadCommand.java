package io.github.hello09x.fakeplayer.core.command.impl;

import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.GRAY;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import dev.jorel.commandapi.executors.CommandArguments;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.http.HttpEventManager;
import io.github.endlesspixel.fakeplayer.core.manager.AutoScheduleManager;
import io.github.endlesspixel.fakeplayer.core.manager.ProxySyncManager;
import io.github.endlesspixel.fakeplayer.core.manager.TpsAdaptiveLimitManager;
import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.economy.EconomyService;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerPingSetter;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerTabTeamManager;
import io.github.hello09x.fakeplayer.core.packet.PacketFakeplayerManager;
import io.github.hello09x.fakeplayer.core.script.ScriptConfig;
import io.github.hello09x.fakeplayer.core.script.ScriptTriggerManager;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

@Singleton
public class ReloadCommand extends AbstractCommand {

  private final FakeplayerConfig config;

  private final PluginTranslator translator;

  private final FakeplayerPingSetter pingSetter;

  private final AiChatConfig aiChatConfig;

  private final TpsAdaptiveLimitManager tpsLimiter;

  private final AutoScheduleManager autoScheduleManager;
  private final ProxySyncManager proxySyncManager;

  private final EconomyService economyService;

  private final PacketFakeplayerManager packetFakeplayerManager;

  private final FakeplayerTabTeamManager tabTeamManager;

  private final ScriptConfig scriptConfig;

  private final ScriptTriggerManager scriptTriggerManager;

  private final HttpEventManager events;

  @Inject
  public ReloadCommand(
      FakeplayerConfig config,
      PluginTranslator translator,
      FakeplayerPingSetter pingSetter,
      AiChatConfig aiChatConfig,
      TpsAdaptiveLimitManager tpsLimiter,
      AutoScheduleManager autoScheduleManager,
      ProxySyncManager proxySyncManager,
      EconomyService economyService,
      PacketFakeplayerManager packetFakeplayerManager,
      FakeplayerTabTeamManager tabTeamManager,
      ScriptConfig scriptConfig,
      ScriptTriggerManager scriptTriggerManager,
      HttpEventManager events) {
    this.config = config;
    this.translator = translator;
    this.pingSetter = pingSetter;
    this.aiChatConfig = aiChatConfig;
    this.tpsLimiter = tpsLimiter;
    this.autoScheduleManager = autoScheduleManager;
    this.proxySyncManager = proxySyncManager;
    this.economyService = economyService;
    this.packetFakeplayerManager = packetFakeplayerManager;
    this.tabTeamManager = tabTeamManager;
    this.scriptConfig = scriptConfig;
    this.scriptTriggerManager = scriptTriggerManager;
    this.events = events;
  }

  /** Reloads every configuration-backed component; returns whether config.yml is out of date. */
  public boolean reloadAll() {
    config.reload();
    events.reload();
    aiChatConfig.reload();
    scriptConfig.reload();
    scriptTriggerManager.reload();
    economyService.reload();
    packetFakeplayerManager.reload();
    pingSetter.restart();
    tabTeamManager.rebuild();
    tpsLimiter.reload();
    autoScheduleManager.reload();
    proxySyncManager.reload();
    return config.isConfigFileOutOfDate();
  }

  public void reload(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    var outOfDate = reloadAll();
    LangUtils.send(sender, translatable("fakeplayer.command.generic.success", GRAY));
    if (outOfDate) {
      LangUtils.send(sender, translatable("fakeplayer.configuration.out-of-date", GRAY));
    }
  }

  public void reloadTranslation(@NotNull CommandSender sender, @NotNull CommandArguments args) {
    translator.reload();
    LangUtils.send(sender, translatable("fakeplayer.command.generic.success"));
  }
}
