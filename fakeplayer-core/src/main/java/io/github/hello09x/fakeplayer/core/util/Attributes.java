package io.github.hello09x.fakeplayer.core.util;

import java.util.ArrayList;
import java.util.NoSuchElementException;
import java.util.logging.Logger;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * @author tanyaofei
 * @since 2025/7/16
 */
public abstract class Attributes {

  /**
   *
   *
   * <ul>
   *   <li><= 1.12.5 GENERIC_MAX_HEALTH
   *   <li>>= 1.21.6 MAX_HEALTH
   * </ul>
   *
   * @return
   */
  public static @NotNull Attribute maxHealth() {
    try {
      return (Attribute) Attribute.class.getField("GENERIC_MAX_HEALTH").get(Attribute.class);
    } catch (NoSuchFieldException | IllegalAccessException e) {
      try {
        return (Attribute) Attribute.class.getField("MAX_HEALTH").get(Attribute.class);
      } catch (Exception e1) {
        throw new NoSuchElementException("No attribute found for MAX_HEALTH or GENERIC_MAX_HEALTH");
      }
    }
  }

  /**
   * 移动速度属性。1.21.3+ 为 {@code MOVEMENT_SPEED}，更早版本为 {@code GENERIC_MOVEMENT_SPEED}。
   *
   * @return 移动速度属性
   */
  public static @NotNull Attribute movementSpeed() {
    for (var name : new String[] {"GENERIC_MOVEMENT_SPEED", "MOVEMENT_SPEED"}) {
      try {
        return (Attribute) Attribute.class.getField(name).get(null);
      } catch (ReflectiveOperationException | NoClassDefFoundError ignored) {
        // 继续尝试其他名称
      }
    }
    throw new NoSuchElementException(
        "No attribute found for MOVEMENT_SPEED or GENERIC_MOVEMENT_SPEED");
  }

  /**
   * 校验并修复假人的移动速度。坏档中 {@code MOVEMENT_SPEED} 小于等于 0 或非有限值时，假人无法正常移动、横扫判定也会失灵；
   * 此时恢复原版默认基础值，并在仍异常时清理修饰符后重试。
   *
   * @param player 假人玩家
   * @param logger 日志记录器，修复时输出告警
   * @return 是否进行了修复
   */
  public static boolean sanitizeMovementSpeed(@NotNull Player player, @Nullable Logger logger) {
    AttributeInstance instance;
    try {
      instance = player.getAttribute(movementSpeed());
    } catch (RuntimeException | NoClassDefFoundError e) {
      return false;
    }
    if (instance == null) {
      return false;
    }

    var value = instance.getValue();
    if (isValidMovementSpeed(value)) {
      return false;
    }

    var fallback = instance.getDefaultValue();
    if (!isValidMovementSpeed(fallback)) {
      fallback = 0.1D;
    }

    instance.setBaseValue(fallback);
    if (!isValidMovementSpeed(instance.getValue())) {
      // 基础值修复后仍异常，通常是被负数修饰符拉低，清理后重新应用默认值
      for (var modifier : new ArrayList<>(instance.getModifiers())) {
        try {
          instance.removeModifier(modifier);
        } catch (RuntimeException ignored) {
          // 单个修饰符移除失败不影响后续修复
        }
      }
      instance.setBaseValue(fallback);
    }

    if (logger != null) {
      logger.warning(
          "Detected invalid movement speed %.4f on fake player '%s'; reset base value to %.4f"
              .formatted(value, player.getName(), fallback));
    }
    return true;
  }

  private static boolean isValidMovementSpeed(double value) {
    return Double.isFinite(value) && value > 0.0D;
  }

  /**
   * 实体交互/攻击距离。优先读取原版 {@code entity_interaction_range} 属性（连同游戏模式、药水等修饰符）， 旧版本没有该属性时退回原版近战距离：生存 3
   * 格、创造 5 格。
   */
  public static double entityInteractionRange(@NotNull Player player) {
    for (var name : new String[] {"ENTITY_INTERACTION_RANGE", "PLAYER_ENTITY_INTERACTION_RANGE"}) {
      try {
        var attribute = (Attribute) Attribute.class.getField(name).get(null);
        var instance = player.getAttribute(attribute);
        if (instance != null) {
          return instance.getValue();
        }
      } catch (ReflectiveOperationException | NoClassDefFoundError ignored) {
        // 继续尝试旧版名称或回退
      }
    }
    return switch (player.getGameMode()) {
      case CREATIVE -> 5.0;
      default -> 3.0;
    };
  }
}
