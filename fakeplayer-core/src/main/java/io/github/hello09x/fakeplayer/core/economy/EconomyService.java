package io.github.hello09x.fakeplayer.core.economy;

import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.RED;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.util.ClassUtils;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 统一的扣费入口。Vault 不可用时整块静默降级。 */
@Singleton
public class EconomyService {

  private static final String CONSOLE = "CONSOLE";
  private static final String VAULT_API_CLASS = "net.milkbowl.vault.economy.Economy";
  private static final String BRIDGE_CLASS =
      EconomyService.class.getPackageName() + ".VaultEconomyBridge";

  private final FakeplayerConfig config;

  private volatile @Nullable EconomyProvider provider;

  @Inject
  public EconomyService(FakeplayerConfig config) {
    this.config = config;
    this.reload();
  }

  public void reload() {
    this.provider = null;
    if (!config.isEconomyEnabled()) {
      return;
    }
    if (!Bukkit.getPluginManager().isPluginEnabled("Vault")
        || !ClassUtils.isClassExists(VAULT_API_CLASS)) {
      Main.getInstance()
          .getLogger()
          .warning("Economy is enabled but Vault is not installed, billing is disabled");
      return;
    }
    try {
      var bridge = Class.forName(BRIDGE_CLASS).getDeclaredConstructor().newInstance();
      this.provider = (EconomyProvider) bridge;
      if (!this.provider.isEnabled()) {
        this.provider = null;
      }
    } catch (Exception e) {
      Main.getInstance()
          .getLogger()
          .warning("Failed to initialize Vault economy: " + e.getMessage());
    }
  }

  public boolean shouldCharge(double amount) {
    return config.isEconomyEnabled() && amount > 0 && provider != null;
  }

  /** 扣费成功（或无需扣费）时返回 true。 */
  public boolean charge(@NotNull CommandSender payer, double amount) {
    if (!shouldCharge(amount) || payer instanceof ConsoleCommandSender) {
      return true;
    }
    if (config.isEconomyOpExempt() && payer.isOp()) {
      return true;
    }
    return charge(Bukkit.getOfflinePlayer(payer.getName()), amount, payer);
  }

  /** 按创建者名称扣费，供无法拿到 CommandSender 的动作使用。 */
  public boolean charge(@Nullable String creatorName, double amount) {
    if (!shouldCharge(amount) || isSkippable(creatorName)) {
      return true;
    }
    var online = Bukkit.getPlayerExact(creatorName);
    if (config.isEconomyOpExempt() && online != null && online.isOp()) {
      return true;
    }
    return charge(Bukkit.getOfflinePlayer(creatorName), amount, online);
  }

  /** 请求前余额校验，用于避免白耗 AI 接口额度。 */
  public boolean canAfford(@Nullable String creatorName, double amount) {
    return this.canAfford(creatorName, amount, null);
  }

  /** 请求前余额校验，余额不足时给在线玩家一条提示。 */
  public boolean canAfford(
      @Nullable String creatorName, double amount, @Nullable CommandSender feedback) {
    if (!shouldCharge(amount)) {
      return true;
    }
    if (isSkippable(creatorName)) {
      return true;
    }
    var online = Bukkit.getPlayerExact(creatorName);
    if (config.isEconomyOpExempt() && online != null && online.isOp()) {
      return true;
    }
    var current = provider;
    if (current == null || current.has(Bukkit.getOfflinePlayer(creatorName), amount)) {
      return true;
    }
    if (feedback != null) {
      feedback.sendMessage(translatable("fakeplayer.economy.insufficient").color(RED));
    }
    return false;
  }

  public void refund(@Nullable String creatorName, double amount) {
    if (!shouldCharge(amount) || isSkippable(creatorName)) {
      return;
    }
    var current = provider;
    if (current != null) {
      current.deposit(Bukkit.getOfflinePlayer(creatorName), amount);
    }
  }

  private boolean charge(OfflinePlayer account, double amount, @Nullable CommandSender feedback) {
    var current = provider;
    if (current == null) {
      return true;
    }
    if (!current.has(account, amount) || !current.withdraw(account, amount)) {
      if (feedback != null) {
        feedback.sendMessage(translatable("fakeplayer.economy.insufficient").color(RED));
      }
      return false;
    }
    return true;
  }

  private static boolean isSkippable(@Nullable String creatorName) {
    return creatorName == null || creatorName.isBlank() || CONSOLE.equals(creatorName);
  }
}
