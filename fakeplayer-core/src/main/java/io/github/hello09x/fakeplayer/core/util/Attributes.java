package io.github.hello09x.fakeplayer.core.util;

import java.util.NoSuchElementException;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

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
