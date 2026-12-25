package io.github.hello09x.fakeplayer.core.manager.naming;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerProfileRepository;
import io.github.hello09x.fakeplayer.core.repository.UsedIdRepository;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NameManagerTest {

  @TempDir Path tempDir;

  private Field instanceField;
  private Main previous;

  @BeforeEach
  void setUp() throws Exception {
    instanceField = Main.class.getDeclaredField("instance");
    instanceField.setAccessible(true);
    previous = (Main) instanceField.get(null);
    var plugin = mock(Main.class);
    when(plugin.getLogger()).thenReturn(Logger.getLogger(getClass().getName()));
    when(plugin.getDataFolder()).thenReturn(tempDir.toFile());
    instanceField.set(null, plugin);
  }

  @AfterEach
  void tearDown() throws Exception {
    instanceField.set(null, previous);
  }

  @Test
  void releaseBoundNameDoesNotDoubleApplyDecoration() throws Exception {
    var profiles = mock(FakeplayerProfileRepository.class);
    var config = mock(FakeplayerConfig.class);
    when(config.getNamePrefix()).thenReturn("Bot_");
    when(config.getNameSuffix()).thenReturn("");

    new NameManager(mock(UsedIdRepository.class), profiles, config).releaseBoundName("Bot_Foo");

    verify(profiles).deleteByName("Bot_Foo");
    verify(profiles, never()).deleteByName("Bot_Bot_Foo");
  }
}
