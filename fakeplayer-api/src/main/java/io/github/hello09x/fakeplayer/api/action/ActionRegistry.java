package io.github.hello09x.fakeplayer.api.action;

import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 假人动作注册表。内置动作与第三方注册的动作都可以通过这里查询。
 *
 * <p>通过 {@code FakeplayerAPI.get().getActionRegistry()} 获取。
 */
public interface ActionRegistry {

  /**
   * @return 名称不区分大小写; 返回 {@code false} 表示同名动作已存在
   */
  boolean register(@NotNull String name, @NotNull ActionFactory factory);

  /**
   * @param translationKey 用于占位符 {@code actions_translated} 的翻译键, 可为 {@code null}
   */
  boolean register(
      @NotNull String name, @Nullable String translationKey, @NotNull ActionFactory factory);

  /**
   * @return 按名称查找调度器工厂, 不存在返回 {@code null}
   */
  @Nullable
  ActionFactory get(@NotNull String name);

  /**
   * @return 动作的翻译键, 未注册或未提供时返回 {@code null}
   */
  @Nullable
  String getTranslationKey(@NotNull String name);

  /**
   * @return 所有已注册动作的原始名称（不可修改）
   */
  @NotNull
  Set<String> names();

  boolean contains(@NotNull String name);
}
