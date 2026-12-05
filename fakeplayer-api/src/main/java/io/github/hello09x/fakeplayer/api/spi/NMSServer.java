package io.github.hello09x.fakeplayer.api.spi;

import java.util.UUID;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface NMSServer {

  /**
   * 创建一名新的玩家加入游戏
   *
   * @param uuid UUID
   * @param name 名称
   * @return 假人
   */
  @NotNull
  NMSServerPlayer newPlayer(@NotNull UUID uuid, @NotNull String name);

  /** 未实现 NBT 支持的版本会忽略额外档案数据。 */
  default @NotNull NMSServerPlayer newPlayer(
      @NotNull UUID uuid, @NotNull String name, @Nullable String snbt) {
    return this.newPlayer(uuid, name);
  }
}
