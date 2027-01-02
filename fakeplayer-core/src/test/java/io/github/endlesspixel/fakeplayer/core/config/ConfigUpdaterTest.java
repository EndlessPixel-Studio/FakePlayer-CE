package io.github.endlesspixel.fakeplayer.core.config;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.devtools.core.config.PluginConfig;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigUpdaterTest {

  @TempDir Path tempDir;

  @Test
  void skipsChildrenOfConflictedSectionsWithoutWritingBrokenYaml() throws Exception {
    var template = "version: 2\nfoo:\n  bar: 1\n";
    var user = "version: 1\nfoo: true\n";
    var plugin = plugin(template);
    var file = tempDir.resolve("config.yml");
    Files.writeString(file, user, UTF_8);

    var result = ConfigUpdater.update(plugin, PluginConfig.CONFIG_FILE_NAME);

    assertTrue(result.changed());
    assertTrue(result.added().isEmpty());
    assertTrue(result.conflicts().contains("foo"));

    var parsed = new YamlConfiguration();
    parsed.loadFromString(Files.readString(file, UTF_8));
    assertEquals(2, parsed.getInt("version"));
    assertEquals(true, parsed.get("foo"));
    assertFalse(parsed.contains("foo.bar"));
  }

  @Test
  void updatesTopLevelVersionInsteadOfNestedKeyWithSameName() throws Exception {
    var template = "version: 2\nfoo: 1\n";
    var user = "custom:\n  version: 1\nversion: 1\n";
    var plugin = plugin(template);
    var file = tempDir.resolve("config.yml");
    Files.writeString(file, user, UTF_8);

    var result = ConfigUpdater.update(plugin, PluginConfig.CONFIG_FILE_NAME);

    assertTrue(result.changed());
    var parsed = new YamlConfiguration();
    parsed.loadFromString(Files.readString(file, UTF_8));
    assertEquals(2, parsed.getInt("version"));
    assertEquals(1, parsed.getInt("custom.version"));
  }

  @Test
  void insertsMissingSectionIntoExistingParent() throws Exception {
    var template = "version: 2\nfoo:\n  bar: 1\n  baz:\n    qux: true\n";
    var user = "version: 1\nfoo:\n  bar: 0\n";
    var plugin = plugin(template);
    var file = tempDir.resolve("config.yml");
    Files.writeString(file, user, UTF_8);

    var result = ConfigUpdater.update(plugin, PluginConfig.CONFIG_FILE_NAME);

    assertTrue(result.changed());
    assertEquals(java.util.List.of("foo.baz"), result.added());
    var parsed = new YamlConfiguration();
    parsed.loadFromString(Files.readString(file, UTF_8));
    assertEquals(0, parsed.getInt("foo.bar"));
    assertTrue(parsed.getBoolean("foo.baz.qux"));
  }

  @Test
  void writesTimestampedBackupIntoConfigBackupDirectory() throws Exception {
    var template = "version: 2\nfoo: 1\n";
    var user = "version: 1\nfoo: 0\n";
    var plugin = plugin(template);
    var file = tempDir.resolve("config.yml");
    Files.writeString(file, user, UTF_8);

    var result = ConfigUpdater.update(plugin, PluginConfig.CONFIG_FILE_NAME);

    assertTrue(result.changed());
    assertTrue(result.backup() != null);
    assertEquals("config-backup", result.backup().getParent().getFileName().toString());
    assertEquals(tempDir.resolve("config-backup"), result.backup().getParent());
    assertTrue(
        result.backup().getFileName().toString().matches("config\\.yml\\.\\d{8}-\\d{6}\\.bak"),
        result.backup().getFileName().toString());
    assertEquals(user, Files.readString(result.backup(), UTF_8));
    assertFalse(Files.exists(tempDir.resolve("config.yml.bak")));

    var original = result.backup();
    Files.writeString(file, "version: 1\nfoo: 0\n", UTF_8);
    var second = ConfigUpdater.update(plugin, PluginConfig.CONFIG_FILE_NAME);
    assertTrue(second.backup() != null);
    assertTrue(Files.exists(original));
    assertFalse(Files.isSameFile(original, second.backup()));
  }

  @Test
  void backupPathAddsSuffixWhenSameTimestampFileExists() throws Exception {
    var dataFolder = tempDir.resolve("plugin");
    Files.createDirectories(dataFolder.resolve("config-backup"));
    var now = LocalDateTime.of(2027, 1, 2, 18, 30, 45);
    var first = ConfigUpdater.backupPath(dataFolder, "config.yml", now);
    assertEquals(dataFolder.resolve("config-backup/config.yml.20270102-183045.bak"), first);
    Files.writeString(first, "old", UTF_8);
    var second = ConfigUpdater.backupPath(dataFolder, "config.yml", now);
    assertEquals(dataFolder.resolve("config-backup/config.yml.20270102-183045-1.bak"), second);
  }

  @Test
  void shallowestAndExcludeDescendantsHandleNestedPaths() {
    assertEquals(
        java.util.List.of("a", "b.c"),
        ConfigUpdater.shallowest(java.util.List.of("a", "a.b", "a.b.c", "b.c", "b.c.d")));
    assertEquals(
        java.util.List.of("a", "d"),
        ConfigUpdater.excludeDescendants(
            java.util.List.of("a", "a.b", "a.b.c", "d"), java.util.List.of("a")));
  }

  private Plugin plugin(String template) throws Exception {
    var plugin = mock(Plugin.class);
    when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
    when(plugin.getResource(PluginConfig.CONFIG_FILE_NAME))
        .thenAnswer(invocation -> new ByteArrayInputStream(template.getBytes(UTF_8)));
    return plugin;
  }
}
