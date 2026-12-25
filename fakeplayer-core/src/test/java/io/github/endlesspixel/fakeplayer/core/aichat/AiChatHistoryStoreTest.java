package io.github.endlesspixel.fakeplayer.core.aichat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AiChatHistoryStoreTest {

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
  void keepsOnlyTheConfiguredTurns() {
    var id = UUID.randomUUID();
    var history = new ArrayDeque<ChatMessage>();
    history.add(ChatMessage.user("old"));
    history.add(ChatMessage.assistant("old reply"));
    history.add(ChatMessage.user("new"));
    history.add(ChatMessage.assistant("new reply"));

    var store = new AiChatHistoryStore(config(2, 1));
    store.save(id, history);
    store.flush();

    var reloaded = new AiChatHistoryStore(config(2, 1)).load(id);
    assertEquals(2, reloaded.size());
    assertEquals(ChatMessage.user("new"), reloaded.pollFirst());
    assertEquals(ChatMessage.assistant("new reply"), reloaded.pollFirst());
  }

  @Test
  void deleteRemovesPersistedHistory() {
    var id = UUID.randomUUID();
    var history = new ArrayDeque<ChatMessage>();
    history.add(ChatMessage.user("hello"));
    history.add(ChatMessage.assistant("hi"));

    var store = new AiChatHistoryStore(config(2, 2));
    store.save(id, history);
    store.flush();

    var cleaner = new AiChatHistoryStore(config(2, 2));
    cleaner.delete(id);
    cleaner.flush();

    assertTrue(new AiChatHistoryStore(config(2, 2)).load(id).isEmpty());
  }

  @Test
  void loadHonorsQueuedDeleteBeforeWriterRuns() throws Exception {
    var id = UUID.randomUUID();
    var history = new ArrayDeque<ChatMessage>();
    history.add(ChatMessage.user("hello"));
    var store = new AiChatHistoryStore(config(2, 2));
    store.save(id, history);
    store.flush();

    var reader = new AiChatHistoryStore(config(2, 2));
    var pendingField = AiChatHistoryStore.class.getDeclaredField("pending");
    pendingField.setAccessible(true);
    @SuppressWarnings("unchecked")
    var pending = (Map<UUID, Object>) pendingField.get(reader);
    var deleteField =
        Class.forName(
                "io.github.endlesspixel.fakeplayer.core.aichat.AiChatHistoryStore$PendingWrite")
            .getDeclaredField("DELETE");
    deleteField.setAccessible(true);
    pending.put(id, deleteField.get(null));

    assertTrue(reader.load(id).isEmpty());
  }

  @Test
  void failedWriteIsRetriedByNextSave() throws Exception {
    var firstId = UUID.randomUUID();
    var secondId = UUID.randomUUID();

    // Make aichat-histories.json a non-empty directory so the atomic move fails.
    var target = tempDir.resolve("aichat-histories.json");
    Files.createDirectory(target);
    Files.writeString(target.resolve("blocker"), "x", StandardCharsets.UTF_8);

    var store = new AiChatHistoryStore(config(2, 2));
    var first = new ArrayDeque<ChatMessage>();
    first.add(ChatMessage.user("first"));
    store.save(firstId, first);

    var pendingField = AiChatHistoryStore.class.getDeclaredField("pending");
    pendingField.setAccessible(true);
    var writingField = AiChatHistoryStore.class.getDeclaredField("writing");
    writingField.setAccessible(true);
    long deadline = System.currentTimeMillis() + 5000;
    while (System.currentTimeMillis() < deadline) {
      @SuppressWarnings("unchecked")
      var pending = (Map<UUID, ?>) pendingField.get(store);
      if (!writingField.getBoolean(store) && pending.containsKey(firstId)) {
        break;
      }
      Thread.sleep(20);
    }
    @SuppressWarnings("unchecked")
    var pending = (Map<UUID, ?>) pendingField.get(store);
    assertTrue(pending.containsKey(firstId), "failed batch should be queued for retry");

    Files.delete(target.resolve("blocker"));
    Files.delete(target);

    var second = new ArrayDeque<ChatMessage>();
    second.add(ChatMessage.user("second"));
    store.save(secondId, second);
    store.flush();

    var reloaded = new AiChatHistoryStore(config(2, 2));
    assertEquals("first", reloaded.load(firstId).peekFirst().content());
    assertEquals("second", reloaded.load(secondId).peekFirst().content());
  }

  private static AiChatConfig config(int maxContext, int maxTurns) {
    var config = mock(AiChatConfig.class);
    when(config.isHistoryPersistEnabled()).thenReturn(true);
    when(config.getMaxContext()).thenReturn(maxContext);
    when(config.getHistoryPersistMaxTurns()).thenReturn(maxTurns);
    return config;
  }
}
