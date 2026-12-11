package io.github.endlesspixel.fakeplayer.core.aichat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import java.lang.reflect.Field;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AiChatClientTest {

  private static Field instanceField;
  private static Main previous;

  @BeforeAll
  static void setUp() throws Exception {
    instanceField = Main.class.getDeclaredField("instance");
    instanceField.setAccessible(true);
    previous = (Main) instanceField.get(null);
    var plugin = mock(Main.class);
    when(plugin.getLogger()).thenReturn(Logger.getLogger(AiChatClientTest.class.getName()));
    instanceField.set(null, plugin);
  }

  @AfterAll
  static void tearDown() throws Exception {
    instanceField.set(null, previous);
  }

  @Test
  void parsesContentAndUsage() {
    var body =
        "{\"choices\":[{\"message\":{\"content\":\"hello\"}}],"
            + "\"usage\":{\"prompt_tokens\":12,\"completion_tokens\":5}}";

    var result = new AiChatClient().parseCompletion(body);

    assertEquals("hello", result.content());
    assertEquals(12L, result.promptTokens());
    assertEquals(5L, result.completionTokens());
  }

  @Test
  void missingUsageFallsBackToZero() {
    var body = "{\"choices\":[{\"message\":{\"content\":\"hey\"}}]}";

    var result = new AiChatClient().parseCompletion(body);

    assertEquals("hey", result.content());
    assertEquals(0L, result.promptTokens());
    assertEquals(0L, result.completionTokens());
  }
}
