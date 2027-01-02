package io.github.endlesspixel.fakeplayer.core.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AuditLogServiceTest {

  @TempDir Path tempDir;

  private FakeplayerConfig config;
  private final Clock clock = Clock.fixed(Instant.parse("2027-01-02T10:20:30Z"), ZoneOffset.UTC);

  @BeforeEach
  void setup() throws Exception {
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("AuditLogServiceTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);
    config = mock(FakeplayerConfig.class);
    when(config.isAuditEnabled()).thenReturn(true);
    when(config.getAuditRetentionDays()).thenReturn(30);
    when(config.isAuditLogCommands()).thenReturn(true);
    when(config.getAuditMaxFileSizeMb()).thenReturn(1);
  }

  @Test
  void writesCommandAndHttpAuditEntriesAsJsonLines() throws Exception {
    var service = new AuditLogService(config, tempDir, clock);
    CommandSender sender = mock(CommandSender.class);
    when(sender.getName()).thenReturn("Admin");
    when(sender.isOp()).thenReturn(true);
    service.recordCommand(sender, "kick", "Bot_1", true, null, "/fp kick Bot_1");
    service.recordHttp(
        "GET",
        "/kick",
        200,
        "success",
        null,
        new HttpApiKey("panel", "p", Set.of("kick")),
        "Bot_1");
    service.shutdown();

    var file = tempDir.resolve("audit-2027-01-02.log");
    assertTrue(Files.isRegularFile(file));
    var lines = Files.readAllLines(file, StandardCharsets.UTF_8);
    assertEquals(2, lines.size());
    assertTrue(lines.get(0).contains("\"source_type\":\"console\""), lines.get(0));
    assertTrue(lines.get(0).contains("\"command_action\":\"kick\""), lines.get(0));
    assertTrue(lines.get(0).contains("\"command\":\"/fp kick Bot_1\""), lines.get(0));
    assertTrue(lines.get(1).contains("\"source_type\":\"http\""), lines.get(1));
    assertTrue(lines.get(1).contains("\"source\":\"panel\""), lines.get(1));
    assertTrue(lines.get(1).contains("\"path\":\"/kick\""), lines.get(1));
    assertTrue(lines.get(1).contains("\"status\":200"), lines.get(1));
    assertEquals(2, service.recent(10).size());
    assertTrue(service.recent(1).get(0).contains("\"http\""), service.recent(1).get(0));
  }

  @Test
  void commandContentIsRedactedAndCanBeDisabled() throws Exception {
    var service = new AuditLogService(config, tempDir, clock);
    CommandSender sender = mock(CommandSender.class);
    when(sender.getName()).thenReturn("Admin");
    service.recordCommand(
        sender, "cmd", "Bot_1", true, null, "/fp cmd Bot_1 /login password secret123");
    service.shutdown();
    var line = service.recent(1).get(0);
    assertTrue(line.contains("password ***"), line);
    assertFalse(line.contains("secret123"), line);

    when(config.isAuditLogCommands()).thenReturn(false);
    var dir2 = tempDir.resolve("second");
    var service2 = new AuditLogService(config, dir2, clock);
    service2.recordCommand(
        sender, "cmd", "Bot_1", true, null, "/fp cmd Bot_1 /login password secret123");
    service2.shutdown();
    var line2 = service2.recent(1).get(0);
    assertFalse(line2.contains("secret123"), line2);
    assertFalse(line2.contains("\"command\":"), line2);
  }

  @Test
  void disabledAuditDoesNotCreateFiles() throws Exception {
    when(config.isAuditEnabled()).thenReturn(false);
    var service = new AuditLogService(config, tempDir, clock);
    service.record("console", "Admin", "kick", "Bot_1", true, null);
    service.shutdown();
    try (var files = Files.list(tempDir)) {
      assertEquals(0, files.count());
    }
  }

  @Test
  void retentionCleanupDeletesExpiredFilesOnly() throws Exception {
    Files.createDirectories(tempDir);
    var old = tempDir.resolve("audit-2026-12-01.log");
    var recent = tempDir.resolve("audit-2027-01-01.log");
    var rolled = tempDir.resolve("audit-2026-12-01.2.log");
    Files.writeString(old, "{}\n", StandardCharsets.UTF_8);
    Files.writeString(rolled, "{}\n", StandardCharsets.UTF_8);
    Files.writeString(recent, "{}\n", StandardCharsets.UTF_8);

    var service = new AuditLogService(config, tempDir, clock);
    service.cleanupExpired(LocalDate.of(2027, 1, 2));
    service.shutdown();
    assertFalse(Files.exists(old));
    assertFalse(Files.exists(rolled));
    assertTrue(Files.exists(recent));
  }

  @Test
  void rollsFilesWhenMaxSizeExceeded() throws Exception {
    var service = new AuditLogService(config, tempDir, clock, 120L);
    for (int i = 0; i < 12; i++) {
      service.record("console", "Admin", "test", "Bot_" + i, true, null);
    }
    service.shutdown();
    try (var files = Files.list(tempDir)) {
      List<Path> logs = files.sorted().toList();
      assertTrue(logs.size() > 1, logs.toString());
      assertTrue(logs.stream().anyMatch(p -> p.getFileName().toString().endsWith(".1.log")));
    }
    assertEquals(12, service.recent(50).size());
  }
}
