package io.github.hello09x.fakeplayer.api.spi;

import lombok.Getter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 动作调度器的抽象基类, 封装与具体动作实现无关、跨版本通用的调度逻辑。
 *
 * <p>调度循环 (等待 / 剩余次数 / 冷却) 只依赖 {@link Action}、{@link ActionSetting} 与 {@link NMSBridge} 这些 api 契约,
 * 不含任何 NMS 代码, 因此上提到 api 模块供 core 与各版本共用。具体的 {@link #action} 由子类在构造期按版本创建: core 的 {@code
 * BaseActionTicker} 创建通用动作, 各版本模块的 {@code ActionTickerImpl} 再补充需要 NMS 的动作 (攻击 / 挖掘 / 使用)。
 */
public abstract class AbstractActionTicker implements ActionTicker {

  protected final NMSBridge bridge;

  /** 当前动作, 子类可在构造期按版本填充 */
  protected @Nullable Action action;

  @NotNull @Getter protected final ActionSetting setting;

  /**
   * @param bridge NMS 桥接
   * @param setting 动作设置
   */
  protected AbstractActionTicker(@NotNull NMSBridge bridge, @NotNull ActionSetting setting) {
    this.bridge = bridge;
    this.setting = setting;
  }

  @Override
  public boolean tick() {
    var currentAction = this.action;
    if (currentAction == null) {
      // 子类未填充 action 时直接结束本 ticker, 避免调用方每 tick 捕获 NPE 刷屏
      return true;
    }

    // 修复使用盾牌无法停止
    if (this.setting.isStop()) {
      currentAction.stop();
      return true;
    }

    if (setting.wait > 0) {
      this.setting.wait--;
      currentAction.inactiveTick();
      return false;
    }

    if (this.setting.remains == 0) {
      currentAction.inactiveTick();
      return true;
    }

    try {
      if (currentAction.tick()) {
        if (this.setting.remains > 0) {
          this.setting.remains--;
        }
      }
    } finally {
      // 声音更新抑制器会抛出异常, 但同样需要进入冷却
      this.setting.wait = this.setting.interval;
    }

    return false;
  }

  @Override
  public void inactiveTick() {
    if (this.action != null) {
      this.action.inactiveTick();
    }
  }

  @Override
  public void stop() {
    if (this.action != null) {
      this.action.stop();
    }
  }
}
