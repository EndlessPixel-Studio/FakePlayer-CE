package io.github.hello09x.fakeplayer.core.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.hello09x.fakeplayer.api.platform.ServerPlatform;
import org.junit.jupiter.api.Test;

class ServerPlatformTest {

  @Test
  void paperAndSpigotAreMutuallyExclusive() {
    assertTrue(ServerPlatform.PAPER.isPaper());
    assertFalse(ServerPlatform.PAPER.isSpigot());
    assertTrue(ServerPlatform.SPIGOT.isSpigot());
    assertFalse(ServerPlatform.SPIGOT.isPaper());
  }

  @Test
  void detectIsCached() {
    var first = ServerPlatform.detect();
    var second = ServerPlatform.detect();
    assertSame(first, second);
  }

  @Test
  void detectReturnsPaperWhenPaperApiPresent() {
    // core 的测试 classpath 含 paper-api, 检测到 Paper 调度类应归入 PAPER 分支
    assertEquals(ServerPlatform.PAPER, ServerPlatform.detect());
  }
}
