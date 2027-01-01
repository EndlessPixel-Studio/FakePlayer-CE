package io.github.endlesspixel.fakeplayer.proxy.batch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.logging.Logger;

/** 代理端批量管理配置, 保存在代理数据目录的 proxy.properties。 */
public final class ProxyBatchConfig {

  public static final String FILE_NAME = "proxy.properties";
  public static final String SECRET_KEY = "secret";

  private final String secret;

  private ProxyBatchConfig(String secret) {
    this.secret = secret == null ? "" : secret.trim();
  }

  public static ProxyBatchConfig loadOrCreate(Path dataDir, Logger logger) {
    try {
      Files.createDirectories(dataDir);
      var file = dataDir.resolve(FILE_NAME);
      if (!Files.isRegularFile(file)) {
        var generated = generateSecret();
        write(file, generated);
        logger.info(
            "Generated proxy batch command secret in "
                + file
                + "; copy it to proxy-sync.secret in every backend config.yml");
        return new ProxyBatchConfig(generated);
      }
      var loaded = readSecret(file);
      if (loaded.isEmpty()) {
        var generated = generateSecret();
        write(file, generated);
        logger.warning(
            "Proxy batch command secret was empty in "
                + file
                + "; generated a new one, copy it to backend proxy-sync.secret");
        return new ProxyBatchConfig(generated);
      }
      return new ProxyBatchConfig(loaded);
    } catch (IOException e) {
      logger.warning("Failed to load " + dataDir.resolve(FILE_NAME) + ": " + e.getMessage());
      return new ProxyBatchConfig("");
    }
  }

  public String secret() {
    return secret;
  }

  public boolean hasSecret() {
    return !secret.isBlank();
  }

  static String readSecret(Path file) throws IOException {
    var lines = Files.readAllLines(file, StandardCharsets.UTF_8);
    for (var raw : lines) {
      var line = raw.strip();
      if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) {
        continue;
      }
      var eq = line.indexOf('=');
      if (eq <= 0) {
        continue;
      }
      if (!SECRET_KEY.equals(line.substring(0, eq).strip())) {
        continue;
      }
      var value = line.substring(eq + 1).strip();
      if (value.length() >= 2
          && ((value.startsWith("\"") && value.endsWith("\""))
              || (value.startsWith("'") && value.endsWith("'")))) {
        value = value.substring(1, value.length() - 1).strip();
      }
      return value;
    }
    return "";
  }

  private static void write(Path file, String secret) throws IOException {
    var content =
        "# FakePlayer-CE proxy batch command secret.\n"
            + "# Copy this value to proxy-sync.secret in every backend server's config.yml.\n"
            + "# 把这个值原样填到每个后端子服 config.yml 的 proxy-sync.secret。\n"
            + SECRET_KEY
            + "="
            + secret
            + "\n";
    Files.writeString(file, content, StandardCharsets.UTF_8);
  }

  private static String generateSecret() {
    var bytes = new byte[32];
    new SecureRandom().nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }
}
