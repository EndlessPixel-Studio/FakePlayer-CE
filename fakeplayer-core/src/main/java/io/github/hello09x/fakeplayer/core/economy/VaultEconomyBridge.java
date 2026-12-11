package io.github.hello09x.fakeplayer.core.economy;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

/** 只在确认 Vault 已启用时才由反射加载，避免未安装 Vault 的服务器触发类解析。 */
public final class VaultEconomyBridge implements EconomyProvider {

  private final Economy economy;

  public VaultEconomyBridge() {
    var registration = Bukkit.getServicesManager().getRegistration(Economy.class);
    if (registration == null) {
      throw new IllegalStateException("Vault economy service is not registered");
    }
    this.economy = registration.getProvider();
  }

  @Override
  public boolean isEnabled() {
    return this.economy.isEnabled();
  }

  @Override
  public boolean has(OfflinePlayer player, double amount) {
    return this.economy.has(player, amount);
  }

  @Override
  public boolean withdraw(OfflinePlayer player, double amount) {
    return this.economy.withdrawPlayer(player, amount).transactionSuccess();
  }

  @Override
  public void deposit(OfflinePlayer player, double amount) {
    this.economy.depositPlayer(player, amount);
  }
}
