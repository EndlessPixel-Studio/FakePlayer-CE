package io.github.endlesspixel.fakeplayer.core.http;

import java.util.List;
import org.jetbrains.annotations.Nullable;

/** HTTP 管理接口的暴露面判断，与 Bukkit 运行时解耦，便于单元测试。 */
final class HttpExposure {

  private HttpExposure() {}

  /** 监听所有地址且没有 Host/Origin 白名单时，接口对任意来源可达。 */
  static boolean withoutAllowlist(@Nullable String host, @Nullable List<String> allowedHosts) {
    var wildcardHost =
        host == null
            || host.isBlank()
            || host.equals("0.0.0.0")
            || host.equals("::")
            || host.equals("*");
    var noAllowlist = allowedHosts == null || allowedHosts.stream().allMatch(String::isBlank);
    return wildcardHost && noAllowlist;
  }
}
