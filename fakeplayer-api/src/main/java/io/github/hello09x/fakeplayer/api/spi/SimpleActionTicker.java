package io.github.hello09x.fakeplayer.api.spi;

import java.util.Objects;
import org.jetbrains.annotations.NotNull;

/** 把一个 {@link Action} 包装成带等待/次数/冷却逻辑的调度器，供第三方动作使用。 */
public final class SimpleActionTicker extends AbstractActionTicker {

  public SimpleActionTicker(
      @NotNull NMSBridge bridge, @NotNull Action action, @NotNull ActionSetting setting) {
    super(bridge, setting);
    this.action = Objects.requireNonNull(action, "action");
  }
}
