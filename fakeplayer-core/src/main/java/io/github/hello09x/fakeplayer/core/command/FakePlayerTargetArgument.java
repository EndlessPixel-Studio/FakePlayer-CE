package io.github.hello09x.fakeplayer.core.command;

import java.util.function.Predicate;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** 标记参数代表一个真实假人目标（区别于脚本名、纯文本名等也叫 name 的参数），供 AllTargetExpansion 识别。 */
interface FakePlayerTargetArgument {

  /**
   * @return 参数自带的假人筛选条件；无筛选条件时返回 {@code null}
   */
  @Nullable
  Predicate<Player> predicate();
}
