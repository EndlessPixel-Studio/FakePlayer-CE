package io.github.hello09x.fakeplayer.core.economy;

import org.bukkit.OfflinePlayer;

/** 经济实现的内部抽象，避免核心代码直接引用 Vault 的类。 */
public interface EconomyProvider {

  boolean isEnabled();

  boolean has(OfflinePlayer player, double amount);

  boolean withdraw(OfflinePlayer player, double amount);

  void deposit(OfflinePlayer player, double amount);
}
