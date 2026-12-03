package io.github.hello09x.fakeplayer.core.entity.action;

import io.github.hello09x.fakeplayer.api.spi.AbstractActionTicker;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.entity.action.impl.*;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * core 层的动作调度器基类。
 *
 * <p>调度循环已上提到 api 的 {@link AbstractActionTicker}, 这里只负责在构造期创建那些 不依赖 NMS、由 core 统一提供的通用动作; 需要 NMS
 * 的动作由各版本模块的子类补充。
 */
public abstract class BaseActionTicker extends AbstractActionTicker {

  public BaseActionTicker(
      @NotNull NMSBridge nms,
      @NotNull Player player,
      @NotNull ActionType action,
      @NotNull ActionSetting setting) {
    super(nms, setting);
    this.action =
        switch (action) {
          case JUMP -> new JumpAction(nms.fromPlayer(player));
          case LOOK_AT_NEAREST_ENTITY -> new LookAtEntityAction(nms.fromPlayer(player));
          case DROP_ITEM -> new DropItemAction(nms.fromPlayer(player), player);
          case DROP_STACK -> new DropStackAction(nms.fromPlayer(player), player);
          case DROP_INVENTORY -> new DropInventoryAction(nms.fromPlayer(player));
          case SAY -> new SayAction(nms.fromPlayer(player), setting.message);
          case GOTO -> new GotoAction(nms.fromPlayer(player), player, setting);
          default -> null; // 子类需要实现其他 Action
        };
  }
}
