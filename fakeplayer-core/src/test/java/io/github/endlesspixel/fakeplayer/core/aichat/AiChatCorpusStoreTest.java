package io.github.endlesspixel.fakeplayer.core.aichat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AiChatCorpusStoreTest {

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
  void distinguishesMessagesWhoseJavaHashCodesCollide() {
    var store = new AiChatCorpusStore(config());
    try {
      assertTrue(store.ingest("Alice", "uv4k"));
      assertTrue(store.ingest("Bob", "utrk"));
    } finally {
      store.flush();
    }
  }

  @Test
  void searchesInsideUnsegmentedChineseSentences() {
    var store = new AiChatCorpusStore(config());
    try {
      store.applySummaries(
          List.of(new AiChatCorpusStore.Entry("summary", "AI", "今天天气很好，适合出去钓鱼", "fp")));
      var results = store.search("今天天气怎么样", 5);
      assertEquals(List.of("今天天气很好，适合出去钓鱼"), results);
    } finally {
      store.flush();
    }
  }

  @Test
  void applySummariesLoadsExistingCorpusBeforeWriting() {
    var first = new AiChatCorpusStore(config());
    first.applySummaries(List.of(new AiChatCorpusStore.Entry("summary", "AI", "old fact", "fp1")));
    first.flush();

    var second = new AiChatCorpusStore(config());
    try {
      // Does not call load() first: must still preserve the persisted summary.
      second.applySummaries(
          List.of(new AiChatCorpusStore.Entry("summary", "AI", "new fact", "fp2")));
    } finally {
      second.flush();
    }

    var reloaded = new AiChatCorpusStore(config());
    try {
      assertEquals(2, reloaded.stats().summaries());
      assertTrue(reloaded.search("old fact", 5).contains("old fact"));
      assertTrue(reloaded.search("new fact", 5).contains("new fact"));
    } finally {
      reloaded.flush();
    }
  }

  @Test
  void evictedFingerprintsReleaseDedupeSlot() {
    var config = config();
    when(config.getLearningMaxEntries()).thenReturn(1);
    var store = new AiChatCorpusStore(config);
    try {
      assertTrue(store.ingest("Alice", "first fact"));
      store.applySummaries(store.drainRawForSummary());
      assertTrue(store.ingest("Bob", "second fact"));
      store.applySummaries(store.drainRawForSummary());
      assertEquals(List.of("second fact"), store.search("second", 5));
    } finally {
      store.flush();
    }

    // 第一条摘要已因容量上限被淘汰, 它的指纹不应残留到磁盘重载后的去重集合
    var reloaded = new AiChatCorpusStore(config);
    try {
      assertEquals(0, reloaded.stats().rawLines());
      assertEquals(1, reloaded.stats().summaries());
      assertTrue(reloaded.ingest("Alice", "first fact"));
      assertFalse(reloaded.ingest("Alice", "first fact"));
    } finally {
      reloaded.flush();
    }
  }

  private static AiChatConfig config() {
    var config = mock(AiChatConfig.class);
    when(config.isLearningEnabled()).thenReturn(true);
    when(config.getLearningMinLength()).thenReturn(2);
    when(config.getLearningMaxLength()).thenReturn(200);
    when(config.getLearningSummarizeEntries()).thenReturn(1);
    when(config.getLearningMaxEntries()).thenReturn(100);
    when(config.getLearningMaxChars()).thenReturn(10_000);
    return config;
  }
}
