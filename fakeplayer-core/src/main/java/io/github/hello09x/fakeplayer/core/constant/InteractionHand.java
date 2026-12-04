package io.github.hello09x.fakeplayer.core.constant;

import lombok.AllArgsConstructor;
import org.bukkit.inventory.EquipmentSlot;

@AllArgsConstructor
public enum InteractionHand {
  MAIN_HAND(EquipmentSlot.HAND),

  OFF_HAND(EquipmentSlot.OFF_HAND);

  final EquipmentSlot slot;
}
