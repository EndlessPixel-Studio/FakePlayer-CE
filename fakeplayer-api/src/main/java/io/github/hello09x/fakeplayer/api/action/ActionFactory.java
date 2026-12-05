package io.github.hello09x.fakeplayer.api.action;

import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionTicker;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/** 根据假人、动作参数和 NMS 桥接创建动作调度器。 */
@FunctionalInterface
public interface ActionFactory {

  @NotNull
  ActionTicker create(
      @NotNull Player fake, @NotNull ActionSetting setting, @NotNull NMSBridge bridge);
}
