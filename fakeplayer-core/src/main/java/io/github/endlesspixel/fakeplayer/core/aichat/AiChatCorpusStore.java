package io.github.endlesspixel.fakeplayer.core.aichat;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;

/**
 * 把公共聊天沉淀为可检索语料: 原文去重入队, 由模型总结成片段后常驻, 回复时按关键词检索。
 *
 * <p>只在 learning.enabled 开启时读写; 文件 IO 在单守护线程上完成, 不触碰 Bukkit 状态。
 */
@Singleton
public class AiChatCorpusStore {

  private static final String FILE_NAME = "aichat-corpus.json";
  private static final String FIELD_RAW = "raw";
  private static final String FIELD_SUMMARIES = "summaries";
  private static final String FIELD_SPEAKER = "speaker";
  private static final String FIELD_TEXT = "text";
  private static final String FIELD_FINGERPRINT = "fingerprint";

  private final AiChatConfig config;
  private final Logger log = Main.getInstance().getLogger();
  private final Gson gson = new Gson();
  private final Path file = new File(Main.getInstance().getDataFolder(), FILE_NAME).toPath();

  private final ExecutorService writer =
      Executors.newSingleThreadExecutor(
          runnable -> {
            var thread = new Thread(runnable, "fakeplayer-aichat-corpus-writer");
            thread.setDaemon(true);
            return thread;
          });

  private final Object lock = new Object();
  private final Deque<Entry> raw = new ArrayDeque<>();
  private final List<Entry> summaries = new ArrayList<>();
  private final Set<String> fingerprints = new HashSet<>();
  private boolean loaded;
  private boolean writeQueued;
  private boolean dirty;
  private boolean closed;

  /** 一条语料。kind 为 raw / summary; fingerprint 用于跨消息去重。 */
  public record Entry(
      @NotNull String kind,
      @NotNull String speaker,
      @NotNull String text,
      @NotNull String fingerprint) {}

  public record Stats(int rawLines, int summaries, int characters) {}

  @Inject
  public AiChatCorpusStore(AiChatConfig config) {
    this.config = config;
  }

  /** 记录一条原始聊天, 返回是否真正入库(通过去重与长度检查)。 */
  public boolean ingest(@NotNull String speaker, @NotNull String message) {
    if (!config.isLearningEnabled()) {
      return false;
    }
    var text = message.trim();
    if (text.length() < config.getLearningMinLength()
        || text.length() > config.getLearningMaxLength()) {
      return false;
    }
    var fingerprint = fingerprint(text);
    synchronized (lock) {
      this.loadLocked();
      if (!this.fingerprints.add(fingerprint)) {
        return false;
      }
      this.raw.addLast(new Entry("raw", speaker, text, fingerprint));
      this.scheduleWriteLocked();
      return true;
    }
  }

  /** 取出并清空待总结的原文, 不足阈值时返回空列表。 */
  public @NotNull List<Entry> drainRawForSummary() {
    if (!config.isLearningEnabled()) {
      return List.of();
    }
    synchronized (lock) {
      this.loadLocked();
      if (this.raw.size() < config.getLearningSummarizeEntries()) {
        return List.of();
      }
      var batch = List.copyOf(this.raw);
      this.raw.clear();
      this.scheduleWriteLocked();
      return batch;
    }
  }

  /** 总结失败时把原文放回队首, 下次再试。 */
  public void restoreRaw(@NotNull List<Entry> entries) {
    if (!config.isLearningEnabled() || entries.isEmpty()) {
      return;
    }
    synchronized (lock) {
      this.loadLocked();
      for (var i = entries.size() - 1; i >= 0; i--) {
        this.raw.addFirst(entries.get(i));
      }
      this.scheduleWriteLocked();
    }
  }

  /** 把总结后的片段写回语料; 入参保留原文 fingerprint 以便去重。 */
  public void applySummaries(@NotNull List<Entry> summarized) {
    if (!config.isLearningEnabled() || summarized.isEmpty()) {
      return;
    }
    synchronized (lock) {
      this.loadLocked();
      for (var entry : summarized) {
        var text = entry.text().trim();
        if (text.isEmpty()) {
          continue;
        }
        this.summaries.add(new Entry("summary", "AI", text, entry.fingerprint()));
      }
      this.trimLocked();
      this.scheduleWriteLocked();
    }
  }

  /** 按关键词检索最相关的片段: 命中的关键词越多越靠前。 */
  public @NotNull List<String> search(@NotNull String query, int limit) {
    if (!config.isLearningEnabled() || limit <= 0) {
      return List.of();
    }
    var terms = keywords(query);
    if (terms.isEmpty()) {
      return List.of();
    }
    synchronized (lock) {
      this.loadLocked();
      return this.summaries.stream()
          .map(entry -> new Scored(entry, score(entry.text(), terms)))
          .filter(scored -> scored.score() > 0)
          .sorted((a, b) -> Integer.compare(b.score(), a.score()))
          .limit(limit)
          .map(scored -> scored.entry().text())
          .toList();
    }
  }

  public @NotNull Stats stats() {
    synchronized (lock) {
      this.loadLocked();
      var chars = this.summaries.stream().mapToInt(entry -> entry.text().length()).sum();
      return new Stats(this.raw.size(), this.summaries.size(), chars);
    }
  }

  /** 清空语料与去重指纹; 即使当前关闭学习也执行, 避免留下旧数据。 */
  public void clear() {
    synchronized (lock) {
      this.loadLocked();
      this.raw.clear();
      this.summaries.clear();
      this.fingerprints.clear();
      this.scheduleWriteLocked();
    }
  }

  /** 关服时等待已排队的写入结束。 */
  public void flush() {
    synchronized (lock) {
      closed = true;
      if (!writeQueued && dirty) {
        enqueueSnapshotLocked();
      }
    }
    try {
      writer.shutdown();
      if (!writer.awaitTermination(5, TimeUnit.SECONDS)) {
        log.warning("AI 语料写盘超时");
      } else {
        List<Entry> rawSnapshot = null;
        List<Entry> summarySnapshot = null;
        synchronized (lock) {
          if (dirty && !writeQueued) {
            writeQueued = true;
            dirty = false;
            rawSnapshot = List.copyOf(this.raw);
            summarySnapshot = List.copyOf(this.summaries);
          }
        }
        if (rawSnapshot != null) {
          this.write(rawSnapshot, summarySnapshot);
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private void trimLocked() {
    while (this.summaries.size() > config.getLearningMaxEntries()) {
      forgetFingerprintLocked(this.summaries.remove(0).fingerprint());
    }
    var budget = config.getLearningMaxChars();
    var chars = this.summaries.stream().mapToInt(entry -> entry.text().length()).sum();
    while (chars > budget && !this.summaries.isEmpty()) {
      var removed = this.summaries.remove(0);
      chars -= removed.text().length();
      forgetFingerprintLocked(removed.fingerprint());
    }
  }

  /** 条目被容量淘汰后, 若队列与语料里都不再引用它的指纹, 一并移除, 避免去重集合无界增长。 */
  private void forgetFingerprintLocked(@NotNull String fingerprint) {
    if (fingerprint.isEmpty()) {
      return;
    }
    for (var entry : this.raw) {
      if (fingerprint.equals(entry.fingerprint())) {
        return;
      }
    }
    for (var entry : this.summaries) {
      if (fingerprint.equals(entry.fingerprint())) {
        return;
      }
    }
    this.fingerprints.remove(fingerprint);
  }

  private void loadLocked() {
    if (loaded) {
      return;
    }
    loaded = true;
    try {
      if (!Files.isRegularFile(file)) {
        return;
      }
      var element = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
      if (!element.isJsonObject()) {
        return;
      }
      var root = element.getAsJsonObject();
      readEntries(root, FIELD_RAW, "raw", this.raw);
      readEntries(root, FIELD_SUMMARIES, "summary", this.summaries);
      // Older files used a 32-bit hashCode; recompute raw fingerprints so dedupe stays
      // consistent with newly ingested messages.
      var migratedRaw = new ArrayDeque<Entry>(this.raw.size());
      for (var entry : this.raw) {
        var migrated =
            new Entry(entry.kind(), entry.speaker(), entry.text(), fingerprint(entry.text()));
        migratedRaw.addLast(migrated);
        this.fingerprints.add(migrated.fingerprint());
      }
      this.raw.clear();
      this.raw.addAll(migratedRaw);
      for (var entry : this.summaries) {
        this.fingerprints.add(entry.fingerprint());
      }
      this.trimLocked();
    } catch (IOException | RuntimeException e) {
      log.warning("读取 AI 语料失败, 将重新写入: " + e.getMessage());
      this.raw.clear();
      this.summaries.clear();
      this.fingerprints.clear();
    }
  }

  private void readEntries(JsonObject root, String field, String kind, Collection<Entry> out) {
    var array = root.get(field);
    if (array == null || !array.isJsonArray()) {
      return;
    }
    for (var element : array.getAsJsonArray()) {
      var entry = toEntry(element, kind);
      if (entry != null) {
        out.add(entry);
      }
    }
  }

  private void scheduleWriteLocked() {
    if (closed) {
      return;
    }
    if (writeQueued) {
      // A snapshot is already being written; remember that a newer snapshot is needed.
      dirty = true;
      return;
    }
    enqueueSnapshotLocked();
  }

  private void enqueueSnapshotLocked() {
    writeQueued = true;
    dirty = false;
    var snapshotRaw = List.copyOf(this.raw);
    var snapshotSummaries = List.copyOf(this.summaries);
    try {
      writer.execute(() -> this.write(snapshotRaw, snapshotSummaries));
    } catch (RuntimeException e) {
      writeQueued = false;
      dirty = true;
      log.warning("排队保存 AI 语料失败: " + e.getMessage());
    }
  }

  private void write(List<Entry> rawBatch, List<Entry> summaryBatch) {
    boolean ok = false;
    try {
      var root = new JsonObject();
      root.add(FIELD_RAW, toArray(rawBatch));
      root.add(FIELD_SUMMARIES, toArray(summaryBatch));
      Files.createDirectories(file.getParent());
      var temp = Files.createTempFile(file.getParent(), "aichat-corpus-", ".tmp");
      try {
        Files.writeString(temp, gson.toJson(root), StandardCharsets.UTF_8);
        try {
          Files.move(
              temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
          Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
      } finally {
        Files.deleteIfExists(temp);
      }
      ok = true;
    } catch (IOException | RuntimeException e) {
      log.warning("保存 AI 语料失败: " + e.getMessage());
    } finally {
      synchronized (lock) {
        writeQueued = false;
        if (!ok) {
          dirty = true;
          return;
        }
        if (dirty && !closed) {
          enqueueSnapshotLocked();
        }
      }
    }
  }

  private JsonArray toArray(List<Entry> entries) {
    var array = new JsonArray();
    for (var entry : entries) {
      var item = new JsonObject();
      item.addProperty(FIELD_SPEAKER, entry.speaker());
      item.addProperty(FIELD_TEXT, entry.text());
      item.addProperty(FIELD_FINGERPRINT, entry.fingerprint());
      array.add(item);
    }
    return array;
  }

  private static Entry toEntry(com.google.gson.JsonElement element, String kind) {
    if (!element.isJsonObject()) {
      return null;
    }
    var object = element.getAsJsonObject();
    var text = stringField(object, FIELD_TEXT);
    if (text == null || text.isEmpty()) {
      return null;
    }
    var speaker = stringField(object, FIELD_SPEAKER);
    var fingerprint = stringField(object, FIELD_FINGERPRINT);
    return new Entry(
        kind, speaker == null ? "?" : speaker, text, fingerprint == null ? "" : fingerprint);
  }

  private static String stringField(JsonObject object, String field) {
    var value = object.get(field);
    return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
  }

  private static String fingerprint(@NotNull String text) {
    var normalized = text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    try {
      var digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(normalized.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      // SHA-256 is required by every Java runtime; keep a fallback for exotic environments.
      return Integer.toHexString(normalized.hashCode());
    }
  }

  private static Set<String> keywords(@NotNull String query) {
    var result = new LinkedHashSet<String>();
    for (var part : query.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
      var term = part.trim();
      if (term.length() < 2) {
        continue;
      }
      var run = new StringBuilder();
      var runCjk = false;
      var i = 0;
      while (i < term.length()) {
        var cp = term.codePointAt(i);
        var cjk = isNoSpaceScript(cp);
        if (run.length() > 0 && cjk != runCjk) {
          addTerms(result, run.toString(), runCjk);
          run.setLength(0);
        }
        run.appendCodePoint(cp);
        runCjk = cjk;
        i += Character.charCount(cp);
      }
      if (run.length() > 0) {
        addTerms(result, run.toString(), runCjk);
      }
    }
    return result;
  }

  private static void addTerms(Set<String> result, String token, boolean cjk) {
    if (!cjk) {
      if (token.length() >= 2) {
        result.add(token);
      }
      return;
    }
    var codePoints = token.codePoints().toArray();
    if (codePoints.length == 1) {
      return;
    }
    if (codePoints.length == 2) {
      result.add(token);
      return;
    }
    // Chinese/Japanese/Korean text has no spaces; bigrams let queries match summaries that
    // contain the phrase inside a longer sentence.
    for (var i = 0; i + 1 < codePoints.length; i++) {
      result.add(
          new StringBuilder()
              .appendCodePoint(codePoints[i])
              .appendCodePoint(codePoints[i + 1])
              .toString());
    }
  }

  private static boolean isNoSpaceScript(int codePoint) {
    var script = Character.UnicodeScript.of(codePoint);
    return script == Character.UnicodeScript.HAN
        || script == Character.UnicodeScript.HIRAGANA
        || script == Character.UnicodeScript.KATAKANA
        || script == Character.UnicodeScript.HANGUL;
  }

  private static int score(@NotNull String text, @NotNull Set<String> terms) {
    var lower = text.toLowerCase(Locale.ROOT);
    var hits = 0;
    for (var term : terms) {
      if (lower.contains(term)) {
        hits++;
      }
    }
    return hits;
  }

  private record Scored(Entry entry, int score) {}
}
