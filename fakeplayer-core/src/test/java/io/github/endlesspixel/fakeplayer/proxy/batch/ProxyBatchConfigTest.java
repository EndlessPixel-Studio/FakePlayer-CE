package io.github.endlesspixel.fakeplayer.proxy.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProxyBatchConfigTest {

  @TempDir Path tempDir;

  private static Logger quietLogger() {
    var logger = Logger.getAnonymousLogger();
    logger.setUseParentHandlers(false);
    return logger;
  }

  @Test
  void createsAndReusesGeneratedSecret() throws Exception {
    var logger = quietLogger();
    var first = ProxyBatchConfig.loadOrCreate(tempDir, logger);
    assertTrue(first.hasSecret());
    assertEquals(64, first.secret().length());
    var file = tempDir.resolve(ProxyBatchConfig.FILE_NAME);
    assertTrue(Files.isRegularFile(file));
    assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("secret=" + first.secret()));

    var second = ProxyBatchConfig.loadOrCreate(tempDir, logger);
    assertEquals(first.secret(), second.secret());
  }

  @Test
  void readsQuotedAndCommentedSecret() throws Exception {
    var file = tempDir.resolve(ProxyBatchConfig.FILE_NAME);
    Files.writeString(
        file, "# comment\n! another\nother=value\nsecret = 'abc123'\n", StandardCharsets.UTF_8);
    var config = ProxyBatchConfig.loadOrCreate(tempDir, quietLogger());
    assertEquals("abc123", config.secret());

    Files.writeString(file, "secret=\"quoted value\"\n", StandardCharsets.UTF_8);
    assertEquals("quoted value", ProxyBatchConfig.readSecret(file));
  }

  @Test
  void regeneratesEmptyOrSecretlessFile() throws Exception {
    var file = tempDir.resolve(ProxyBatchConfig.FILE_NAME);
    Files.writeString(file, "# only comments\n", StandardCharsets.UTF_8);
    var config = ProxyBatchConfig.loadOrCreate(tempDir, quietLogger());
    assertTrue(config.hasSecret());
    assertEquals(config.secret(), ProxyBatchConfig.readSecret(file));
  }

  @Test
  void returnsEmptySecretWhenFileCannotBeRead() throws Exception {
    var file = tempDir.resolve(ProxyBatchConfig.FILE_NAME);
    Files.createDirectory(file);
    var config = ProxyBatchConfig.loadOrCreate(tempDir, quietLogger());
    assertNotNull(config);
    assertFalse(config.hasSecret());
  }
}
