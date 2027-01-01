package io.github.hello09x.fakeplayer.core.util;

import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.SneakyThrows;
import org.jetbrains.annotations.NotNull;

public class InternalAddressGenerator {

  /** 127.0.0.1 ~ 127.255.255.254; 127.0.0.0 与 127.255.255.255 (广播地址) 都不使用 */
  private static final int MAX_IP = 0xfffffe;

  private final AtomicInteger next = new AtomicInteger(1);

  /**
   * 获取下一个 IP 地址
   *
   * @return IP 地址
   */
  @SneakyThrows
  public @NotNull InetAddress next() {
    while (true) {
      var ip = next.get();
      // 用 CAS 环绕而不是 getAndIncrement + set: 并发召唤假人时, 后者会越过 0xfffffe
      // 生成 127.255.255.255 (广播地址) 或回绕到已分配过的 IP, 且 set 会覆盖别的线程的新值
      if (!next.compareAndSet(ip, ip >= MAX_IP ? 1 : ip + 1)) {
        continue;
      }
      var p2 = (ip >> 16) & 0xff;
      var p3 = (ip >> 8) & 0xff;
      var p4 = ip & 0xff;
      return InetAddress.getByAddress(new byte[] {127, (byte) p2, (byte) p3, (byte) p4});
    }
  }
}
