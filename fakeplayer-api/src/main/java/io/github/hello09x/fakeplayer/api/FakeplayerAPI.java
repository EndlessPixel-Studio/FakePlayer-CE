package io.github.hello09x.fakeplayer.api;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * FakePlayer-CE 的公共 API 入口, 供其他插件查询假人信息。
 *
 * <p>典型用法 (例如登录插件跳过假人):
 *
 * <pre>{@code
 * if (FakeplayerAPI.isAvailable() && FakeplayerAPI.get().isFake(player)) {
 *   return; // 假人, 不要求登录
 * }
 * }</pre>
 *
 * <p>接入方式: 将 FakePlayer-CE 发布的 jar 作为 {@code compileOnly} 依赖加入你的插件 (API 类已包含在发布包内), 并在 {@code
 * plugin.yml} 中声明 {@code softdepend: [FakePlayer-CE]}。使用本类前请先用 {@link #isAvailable()} 判断: 未安装
 * FakePlayer-CE 或插件未启用时返回 {@code false}, 此时 {@link #get()} 返回 {@code null}。
 *
 * <p>本类自身不引用 FakePlayer-CE 的实现类, 只要调用方把本类所在的 API 类放入 classpath, 即可在未安装 FakePlayer-CE 的服务器上安全加载并按
 * {@code isAvailable()} 降级。
 */
public final class FakeplayerAPI {

  private static volatile @Nullable FakeplayerApi instance;

  private FakeplayerAPI() {}

  /**
   * FakePlayer-CE 是否已安装、启用并注册了 API 实现。
   *
   * @return API 是否可用
   */
  public static boolean isAvailable() {
    return instance != null;
  }

  /**
   * 获取 API 实例。
   *
   * <p>调用前建议先用 {@link #isAvailable()} 判断, 否则在服务器未安装 FakePlayer-CE 时会返回 {@code null}。
   *
   * @return API 实例, 尚不可用时返回 {@code null}
   */
  public static @Nullable FakeplayerApi get() {
    return instance;
  }

  /**
   * 注册 API 实现。此方法仅供 FakePlayer-CE 内部调用, 其他插件请勿调用。
   *
   * @param api API 实现
   */
  public static void register(@NotNull FakeplayerApi api) {
    instance = api;
  }

  /**
   * 注销 API 实现。此方法仅供 FakePlayer-CE 内部调用, 其他插件请勿调用。
   *
   * <p>只注销当前注册的实例, 避免重复注册时误清除新的实现。
   *
   * @param api 之前注册的实现
   */
  public static void unregister(@NotNull FakeplayerApi api) {
    if (instance == api) {
      instance = null;
    }
  }
}
