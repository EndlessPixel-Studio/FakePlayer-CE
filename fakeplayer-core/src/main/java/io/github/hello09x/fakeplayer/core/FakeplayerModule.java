package io.github.hello09x.fakeplayer.core;

import com.google.inject.AbstractModule;
import com.google.inject.Provides;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.manager.ProxySyncManager;
import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.api.action.ActionRegistry;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.manager.action.ActionRegistryImpl;
import io.github.hello09x.fakeplayer.core.manager.invsee.InvseeManager;
import io.github.hello09x.fakeplayer.core.manager.invsee.OpenInvInvseeManagerImpl;
import io.github.hello09x.fakeplayer.core.manager.invsee.SimpleInvseeManagerImpl;
import io.github.hello09x.fakeplayer.core.packet.PacketFakeplayerManager;
import io.github.hello09x.fakeplayer.core.placeholder.FakeplayerPlaceholderExpansion;
import io.github.hello09x.fakeplayer.core.placeholder.FakeplayerPlaceholderExpansionImpl;
import io.github.hello09x.fakeplayer.core.util.ClassUtils;
import java.util.ServiceLoader;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class FakeplayerModule extends AbstractModule {

  private static final Logger log = Main.getInstance().getLogger();

  @Override
  protected void configure() {
    super.bind(Plugin.class).toInstance(Main.getInstance());
    super.bind(ActionRegistry.class).to(ActionRegistryImpl.class).in(Singleton.class);
  }

  @Provides
  @Singleton
  public @NotNull InvseeManager invseeManager(
      FakeplayerConfig config, FakeplayerManager fakeplayerManager, FakeplayerList fakeplayerList) {
    return switch (config.getInvseeImplement()) {
      case SIMPLE -> new SimpleInvseeManagerImpl(fakeplayerManager, fakeplayerList, config);
      case AUTO -> {
        if (Bukkit.getPluginManager().isPluginEnabled("OpenInv")
            && ClassUtils.isClassExists("com.lishid.openinv.IOpenInv")) {
          log.info("Using OpenInv as invsee implement");
          yield new OpenInvInvseeManagerImpl(fakeplayerManager, fakeplayerList, config);
        }
        log.info("Using simple invsee implement");
        yield new SimpleInvseeManagerImpl(fakeplayerManager, fakeplayerList, config);
      }
    };
  }

  @SuppressWarnings("PMD.UnusedPrivateMethod")
  @Provides
  @Singleton
  private @NotNull NMSBridge nmsBridge(FakeplayerConfig config) {
    var loader = ServiceLoader.load(NMSBridge.class, NMSBridge.class.getClassLoader());
    if (config.isForcedExecution()) {
      // 忽略版本检查, 以第一个可用的 NMSBridge 实现兜底 (可能不兼容, 风险自负)
      return loader.stream()
          .map(ServiceLoader.Provider::get)
          .findFirst()
          .orElseThrow(() -> new ExceptionInInitializerError("No NMSBridge implementation found"));
    }

    var bridge =
        loader.stream()
            .map(ServiceLoader.Provider::get)
            .filter(NMSBridge::isSupported)
            .findAny()
            .orElse(null);

    if (bridge == null) {
      throw new ExceptionInInitializerError(
          "Unsupported Minecraft version: " + Bukkit.getMinecraftVersion());
    }
    return bridge;
  }

  @SuppressWarnings("PMD.UnusedPrivateMethod")
  @Singleton
  @Provides
  private @Nullable FakeplayerPlaceholderExpansion fakeplayerPlaceholderExpansion(
      FakeplayerManager fakeplayerManager,
      ActionManager actionManager,
      ActionRegistry actionRegistry,
      PluginTranslator translator,
      PacketFakeplayerManager packetFakeplayerManager,
      ProxySyncManager proxySyncManager) {
    if (!Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")
        || !ClassUtils.isClassExists("me.clip.placeholderapi.expansion.PlaceholderExpansion")) {
      return null;
    }
    return new FakeplayerPlaceholderExpansionImpl(
        fakeplayerManager,
        actionManager,
        actionRegistry,
        translator,
        packetFakeplayerManager,
        proxySyncManager);
  }
}
