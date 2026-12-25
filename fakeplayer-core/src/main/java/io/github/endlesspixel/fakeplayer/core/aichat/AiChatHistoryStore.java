package io.github.endlesspixel.fakeplayer.core.aichat;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 按假人 UUID 异步保存 AI 对话历史, 只在 history-persist 开启时读写 */
@Singleton
public class AiChatHistoryStore {

  private static final String FILE_NAME = "aichat-histories.json";
  private static final String FIELD_MESSAGES = "messages";
  private static final String FIELD_ROLE = "role";
  private static final String FIELD_CONTENT = "content";

  private final AiChatConfig config;
  private final Logger log = Main.getInstance().getLogger();
  private final Gson gson = new Gson();
  private final Path file = new File(Main.getInstance().getDataFolder(), FILE_NAME).toPath();

  /** 写盘线程只处理 JSON 与文件 IO, 不访问 Bukkit 状态 */
  private final ExecutorService writer =
      Executors.newSingleThreadExecutor(
          runnable -> {
            var thread = new Thread(runnable, "fakeplayer-aichat-history-writer");
            thread.setDaemon(true);
            return thread;
          });

  /** 待写任务, messages 为 null 表示删除; 由 writeLock 保护 */
  private final Map<UUID, PendingWrite> pending = new HashMap<>();

  /** 正在写盘的任务; 与 pending 一起保证 load 不会读到写盘前的旧文件 */
  private final Map<UUID, PendingWrite> inFlight = new HashMap<>();

  private final Object writeLock = new Object();
  private boolean writing;
  private boolean closed;

  @Inject
  public AiChatHistoryStore(AiChatConfig config) {
    this.config = config;
  }

  /** 首次对话时载入该假人的历史; 未开启持久化或文件损坏时返回空 */
  public @NotNull Deque<ChatMessage> load(@NotNull UUID id) {
    var result = new ArrayDeque<ChatMessage>();
    if (!config.isHistoryPersistEnabled()) {
      return result;
    }
    var limit = this.messageLimit();
    if (limit <= 0) {
      return result;
    }
    PendingWrite queued;
    synchronized (writeLock) {
      queued = pending.get(id);
      if (queued == null) {
        queued = inFlight.get(id);
      }
    }
    if (queued != null) {
      if (queued.messages() == null) {
        return result;
      }
      addTrimmed(result, queued.messages(), limit);
      return result;
    }
    try {
      var arrayElement = this.readRoot().get(id.toString());
      if (arrayElement == null || !arrayElement.isJsonArray()) {
        return result;
      }
      for (var element : arrayElement.getAsJsonArray()) {
        var message = toMessage(element);
        if (message != null) {
          result.addLast(message);
        }
      }
      while (result.size() > limit) {
        result.removeFirst();
      }
    } catch (IOException | RuntimeException e) {
      log.warning("读取 AI 对话历史失败: " + e.getMessage());
    }
    return result;
  }

  /** 把最新历史排队写盘; 调用方只复制消息, 文件 IO 在后台执行 */
  public void save(@NotNull UUID id, @NotNull Deque<ChatMessage> history) {
    var limit = this.messageLimit();
    if (!config.isHistoryPersistEnabled() || limit <= 0) {
      return;
    }
    List<ChatMessage> messages;
    synchronized (history) {
      messages = new ArrayList<>(history);
    }
    if (messages.size() > limit) {
      messages = messages.subList(messages.size() - limit, messages.size());
    }
    if (messages.isEmpty()) {
      this.delete(id);
      return;
    }
    this.enqueue(id, new PendingWrite(List.copyOf(messages)));
  }

  /** 移除假人时清理存档; 即使当前关闭持久化也要清理, 避免留下旧数据 */
  public void delete(@NotNull UUID id) {
    this.enqueue(id, PendingWrite.DELETE);
  }

  /** 关服时等待已排队的写入结束 */
  public void flush() {
    synchronized (writeLock) {
      closed = true;
      if (!pending.isEmpty() && !writing) {
        writing = true;
        try {
          writer.execute(this::drain);
        } catch (RuntimeException e) {
          writing = false;
          log.warning("排队保存 AI 对话历史失败: " + e.getMessage());
        }
      }
    }
    try {
      writer.shutdown();
      if (!writer.awaitTermination(5, TimeUnit.SECONDS)) {
        log.warning("AI 对话历史写盘超时");
      } else if (!pending.isEmpty()) {
        // The writer may have stopped right after a transient IO failure; retry once.
        drain();
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private void enqueue(@NotNull UUID id, @NotNull PendingWrite write) {
    synchronized (writeLock) {
      if (closed) {
        return;
      }
      pending.put(id, write);
      if (writing) {
        return;
      }
      writing = true;
      try {
        writer.execute(this::drain);
      } catch (RuntimeException e) {
        writing = false;
        log.warning("排队保存 AI 对话历史失败: " + e.getMessage());
      }
    }
  }

  private void drain() {
    while (true) {
      Map<UUID, PendingWrite> batch;
      synchronized (writeLock) {
        if (pending.isEmpty()) {
          writing = false;
          return;
        }
        batch = new HashMap<>(pending);
        pending.clear();
        inFlight.putAll(batch);
      }
      try {
        var root = this.readRoot();
        for (var entry : batch.entrySet()) {
          if (entry.getValue().messages() == null) {
            root.remove(entry.getKey().toString());
            continue;
          }
          root.add(entry.getKey().toString(), toArray(entry.getValue().messages()));
        }
        this.writeRoot(root);
        synchronized (writeLock) {
          batch.forEach(inFlight::remove);
        }
      } catch (IOException | RuntimeException e) {
        log.warning("保存 AI 对话历史失败: " + e.getMessage());
        synchronized (writeLock) {
          // Keep failed writes (unless a newer write for the same id arrived) so a later
          // enqueue/flush retries them instead of silently dropping the batch.
          batch.forEach(
              (id, write) -> {
                pending.putIfAbsent(id, write);
                inFlight.remove(id, write);
              });
          writing = false;
          return;
        }
      }
    }
  }

  private @NotNull JsonArray toArray(@NotNull List<ChatMessage> messages) {
    var array = new JsonArray();
    for (var message : messages) {
      var item = new JsonObject();
      item.addProperty(FIELD_ROLE, message.role());
      item.addProperty(FIELD_CONTENT, message.content());
      array.add(item);
    }
    return array;
  }

  private @NotNull JsonObject readRoot() throws IOException {
    if (!Files.isRegularFile(file)) {
      return new JsonObject();
    }
    try {
      var element = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
      return element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    } catch (RuntimeException e) {
      log.warning("AI 对话历史文件已损坏, 将重新写入: " + file.getFileName());
      return new JsonObject();
    }
  }

  private void writeRoot(@NotNull JsonObject root) throws IOException {
    Files.createDirectories(file.getParent());
    var temp = Files.createTempFile(file.getParent(), "aichat-histories-", ".tmp");
    try {
      Files.writeString(temp, gson.toJson(root), StandardCharsets.UTF_8);
      try {
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException e) {
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
      }
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  private static void addTrimmed(
      @NotNull Deque<ChatMessage> target, @NotNull List<ChatMessage> messages, int limit) {
    var start = Math.max(0, messages.size() - limit);
    for (var i = start; i < messages.size(); i++) {
      target.addLast(messages.get(i));
    }
  }

  private int messageLimit() {
    var context = config.getMaxContext();
    var turns = config.getHistoryPersistMaxTurns();
    if (context <= 0 || turns <= 0) {
      return 0;
    }
    return Math.min(context, turns) * 2;
  }

  private static @Nullable ChatMessage toMessage(@NotNull JsonElement element) {
    if (!element.isJsonObject()) {
      return null;
    }
    var object = element.getAsJsonObject();
    var role = object.get(FIELD_ROLE);
    var content = object.get(FIELD_CONTENT);
    if (role == null || content == null || !role.isJsonPrimitive() || !content.isJsonPrimitive()) {
      return null;
    }
    var roleText = role.getAsString();
    if (!ChatMessage.ROLE_USER.equals(roleText)
        && !ChatMessage.ROLE_ASSISTANT.equals(roleText)
        && !ChatMessage.ROLE_SYSTEM.equals(roleText)) {
      return null;
    }
    return new ChatMessage(roleText, content.getAsString());
  }

  private record PendingWrite(@Nullable List<ChatMessage> messages) {

    private static final PendingWrite DELETE = new PendingWrite(null);
  }
}
