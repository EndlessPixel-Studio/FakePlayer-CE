package io.github.hello09x.fakeplayer.core.economy;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.api.event.FakeplayerSayEvent;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** 把 Vault 计费挂到可取消的前置事件上，第三方插件仍可继续拦截。 */
@Singleton
public class EconomyListener implements Listener {

  private final EconomyService economy;
  private final FakeplayerConfig config;
  private final FakeplayerList players;

  @Inject
  public EconomyListener(EconomyService economy, FakeplayerConfig config, FakeplayerList players) {
    this.economy = economy;
    this.config = config;
    this.players = players;
  }

  @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
  public void onSay(FakeplayerSayEvent event) {
    var cost = config.getEconomySayCost();
    if (!economy.shouldCharge(cost)) {
      return;
    }
    var fake = players.getByUUID(event.getPlayer().getUniqueId());
    if (fake == null) {
      return;
    }
    if (!economy.charge(fake.getCreator().getName(), cost)) {
      event.setCancelled(true);
    }
  }
}
