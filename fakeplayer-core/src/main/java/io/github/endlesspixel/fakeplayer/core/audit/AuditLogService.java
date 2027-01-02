package io.github.endlesspixel.fakeplayer.core.audit;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 管理操作与 HTTP API 调用的异步审计日志。
 *
 * <p>每条记录写成一行 JSON（JSON Lines），按天分文件保存到 {@code audit/}；写操作全部在单独的后台线程执行，队列满时丢弃记录并计数，绝不阻塞主线程或 HTTP
 * 工作线程。
 */
@Singleton
public class AuditLogService {

  private static final Logger log = Main.getInstance().getLogger();
  private static final DateTimeFormatter TIMESTAMP =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
  private static final DateTimeFormatter DAY = DateTimeFormatter.ISO_LOCAL_DATE;
  private static final Pattern SECRET =
      Pattern.compile(
          "(?i)\\b(password|passwd|token|secret|authorization)(\\s*[=:]\\s*|\\s+)(\\S+)");
  private static final String FILE_PREFIX = "audit-";
  private static final int QUEUE_CAPACITY = 4096;

  private static volatile AuditLogService current;

  private final FakeplayerConfig config;
  private final Path directory;
  private final Clock clock;
  private final long maxFileBytesOverride;
  private final BlockingQueue<String> queue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
  private final AtomicLong dropped = new AtomicLong();
  private final Object writerLock = new Object();
  private volatile boolean stopping;
  private @Nullable Thread writerThread;
  private LocalDate currentDate;
  private @Nullable Path currentFile;
  private long currentSize;
  private int currentIndex;

  @Inject
  public AuditLogService(FakeplayerConfig config) {
    this(config, null, null, 0L);
  }

  public AuditLogService(FakeplayerConfig config, @Nullable Path directory, @Nullable Clock clock) {
    this(config, directory, clock, 0L);
  }

  public AuditLogService(
      FakeplayerConfig config,
      @Nullable Path directory,
      @Nullable Clock clock,
      long maxFileBytesOverride) {
    this.config = config;
    this.directory =
        directory != null
            ? directory
            : Main.getInstance().getDataFolder().toPath().resolve("audit");
    this.clock = clock == null ? Clock.systemDefaultZone() : clock;
    this.maxFileBytesOverride = maxFileBytesOverride;
    current = this;
  }

  public static @Nullable AuditLogService current() {
    return current;
  }

  public boolean isEnabled() {
    return config.isAuditEnabled();
  }

  public long droppedCount() {
    return dropped.get();
  }

  /** 记录一条通用审计事件；未启用审计时直接丢弃。 */
  public void record(
      @NotNull String sourceType,
      @Nullable String source,
      @NotNull String action,
      @Nullable String target,
      boolean success,
      @Nullable String error) {
    if (!isEnabled()) {
      return;
    }
    var data = new LinkedHashMap<String, Object>();
    data.put("time", LocalDateTime.now(clock).format(TIMESTAMP));
    data.put("source_type", sourceType);
    data.put("source", source);
    data.put("action", action);
    data.put("target", target);
    data.put("result", success ? "success" : "failure");
    if (error != null && !error.isBlank()) {
      data.put("error", error);
    }
    enqueue(data);
  }

  /** 记录一条命令审计事件；只有开启 audit.log-commands 时才保存命令原文（会脱敏 password/token 等字段）。 */
  public void recordCommand(
      @Nullable CommandSender sender,
      @NotNull String action,
      @Nullable String target,
      boolean success,
      @Nullable String error,
      @Nullable String commandContent) {
    if (!isEnabled()) {
      return;
    }
    var data = new LinkedHashMap<String, Object>();
    data.put("time", LocalDateTime.now(clock).format(TIMESTAMP));
    if (sender instanceof Player) {
      data.put("source_type", "player");
    } else {
      data.put("source_type", "console");
    }
    data.put("source", sender == null ? "unknown" : sender.getName());
    data.put("action", "command");
    data.put("command_action", action);
    data.put("target", target);
    data.put("result", success ? "success" : "failure");
    if (error != null && !error.isBlank()) {
      data.put("error", error);
    }
    if (commandContent != null && config.isAuditLogCommands()) {
      data.put("command", redact(commandContent));
    }
    enqueue(data);
  }

  /** 记录一次 HTTP API 调用。 */
  public void recordHttp(
      @NotNull String method,
      @NotNull String path,
      int status,
      @NotNull String result,
      @Nullable String detail,
      @Nullable HttpApiKey key,
      @Nullable String target) {
    if (!isEnabled()) {
      return;
    }
    var data = new LinkedHashMap<String, Object>();
    data.put("time", LocalDateTime.now(clock).format(TIMESTAMP));
    data.put("source_type", "http");
    data.put("source", key == null ? "unknown" : key.name());
    data.put("action", "http");
    data.put("method", method);
    data.put("path", path);
    data.put("status", status);
    data.put("target", target);
    data.put("result", result);
    if (detail != null && !detail.isBlank()) {
      data.put("detail", detail);
    }
    enqueue(data);
  }

  private void enqueue(Map<String, Object> data) {
    startWriterIfNeeded();
    if (!queue.offer(toJson(data))) {
      dropped.incrementAndGet();
    }
  }

  private void startWriterIfNeeded() {
    if (writerThread != null) {
      return;
    }
    synchronized (writerLock) {
      if (writerThread != null || stopping) {
        return;
      }
      try {
        Files.createDirectories(directory);
      } catch (IOException e) {
        log.log(Level.WARNING, "Failed to create audit directory: " + directory, e);
      }
      var thread = new Thread(this::writerLoop, "FakePlayer-CE Audit Writer");
      thread.setDaemon(true);
      thread.start();
      writerThread = thread;
    }
  }

  private void writerLoop() {
    while (!stopping || !queue.isEmpty()) {
      String first;
      try {
        first = queue.poll(500L, TimeUnit.MILLISECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      }
      if (first == null) {
        continue;
      }
      var batch = new ArrayList<String>(64);
      batch.add(first);
      queue.drainTo(batch, 255);
      try {
        writeBatch(batch);
      } catch (IOException e) {
        log.log(Level.WARNING, "Failed to write audit log", e);
      }
    }
  }

  private void writeBatch(List<String> lines) throws IOException {
    Files.createDirectories(directory);
    for (var line : lines) {
      var today = LocalDate.now(clock);
      if (currentFile == null || !today.equals(currentDate)) {
        cleanupExpired(today);
        currentDate = today;
        openFile(today, false);
      }
      var bytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
      var maxBytes = maxFileBytes();
      if (currentSize > 0 && currentSize + bytes.length > maxBytes) {
        openFile(today, true);
      }
      Files.write(
          currentFile,
          bytes,
          StandardOpenOption.CREATE,
          StandardOpenOption.WRITE,
          StandardOpenOption.APPEND);
      currentSize += bytes.length;
    }
  }

  private void openFile(LocalDate date, boolean next) throws IOException {
    if (next) {
      currentIndex++;
    } else {
      currentIndex = 0;
    }
    var maxBytes = maxFileBytes();
    Path file = fileFor(date, currentIndex);
    if (!next) {
      while (Files.exists(file) && Files.size(file) >= maxBytes) {
        currentIndex++;
        file = fileFor(date, currentIndex);
      }
    } else if (Files.exists(file)) {
      while (Files.exists(file) && Files.size(file) >= maxBytes) {
        currentIndex++;
        file = fileFor(date, currentIndex);
      }
    }
    currentFile = file;
    currentSize = Files.exists(file) ? Files.size(file) : 0L;
  }

  private Path fileFor(LocalDate date, int index) {
    var name = FILE_PREFIX + date.format(DAY) + (index == 0 ? "" : "." + index) + ".log";
    return directory.resolve(name);
  }

  private long maxFileBytes() {
    if (maxFileBytesOverride > 0) {
      return maxFileBytesOverride;
    }
    return Math.max(1L, config.getAuditMaxFileSizeMb()) * 1024L * 1024L;
  }

  /** 清理超过保留天数的审计日志。 */
  public void cleanupExpired(LocalDate today) {
    if (!Files.isDirectory(directory)) {
      return;
    }
    int retentionDays = config.getAuditRetentionDays();
    if (retentionDays <= 0) {
      return;
    }
    var cutoff = today.minusDays(retentionDays);
    try (Stream<Path> files = Files.list(directory)) {
      files
          .filter(Files::isRegularFile)
          .filter(
              p -> {
                var name = p.getFileName().toString();
                if (!name.startsWith(FILE_PREFIX) || !name.endsWith(".log")) {
                  return false;
                }
                var dayPart = name.substring(FILE_PREFIX.length(), name.length() - 4);
                var dot = dayPart.indexOf('.');
                if (dot >= 0) {
                  dayPart = dayPart.substring(0, dot);
                }
                try {
                  return LocalDate.parse(dayPart, DAY).isBefore(cutoff);
                } catch (RuntimeException ignored) {
                  return false;
                }
              })
          .forEach(
              p -> {
                try {
                  Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
              });
    } catch (IOException e) {
      log.log(Level.WARNING, "Failed to clean up old audit logs", e);
    }
  }

  /** 读取最近 limit 条审计记录，按时间从新到旧返回 JSON 行。 */
  public @NotNull List<String> recent(int limit) {
    if (limit <= 0 || !Files.isDirectory(directory)) {
      return List.of();
    }
    List<Path> files;
    try (Stream<Path> stream = Files.list(directory)) {
      files =
          stream
              .filter(Files::isRegularFile)
              .filter(
                  p -> {
                    var name = p.getFileName().toString();
                    return name.startsWith(FILE_PREFIX) && name.endsWith(".log");
                  })
              .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
              .toList();
    } catch (IOException e) {
      log.log(Level.WARNING, "Failed to list audit logs", e);
      return List.of();
    }
    var result = new ArrayList<String>(Math.min(limit, 200));
    for (var file : files) {
      if (result.size() >= limit) {
        break;
      }
      var tail = new ArrayDeque<String>(limit);
      try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
        lines
            .filter(line -> !line.isBlank())
            .forEach(
                line -> {
                  if (tail.size() >= limit) {
                    tail.pollFirst();
                  }
                  tail.addLast(line);
                });
      } catch (IOException e) {
        continue;
      }
      while (!tail.isEmpty() && result.size() < limit) {
        result.add(tail.pollLast());
      }
    }
    return result;
  }

  /** 停止写入线程并尽量把队列中的日志刷盘。 */
  public void shutdown() {
    stopping = true;
    Thread thread;
    synchronized (writerLock) {
      thread = writerThread;
      writerThread = null;
    }
    if (thread != null) {
      try {
        thread.join(2000L);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }

  public static @NotNull String redact(@NotNull String text) {
    return SECRET.matcher(text).replaceAll("$1$2***");
  }

  private static @NotNull String toJson(@NotNull Map<String, Object> data) {
    var builder = new StringBuilder(160).append('{');
    boolean first = true;
    for (var entry : data.entrySet()) {
      if (!first) {
        builder.append(',');
      }
      first = false;
      appendString(builder, entry.getKey());
      builder.append(':');
      var value = entry.getValue();
      if (value == null) {
        builder.append("null");
      } else if (value instanceof Number || value instanceof Boolean) {
        builder.append(value);
      } else {
        appendString(builder, String.valueOf(value));
      }
    }
    return builder.append('}').toString();
  }

  private static void appendString(StringBuilder builder, String value) {
    builder.append('"');
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '"' -> builder.append("\\\"");
        case '\\' -> builder.append("\\\\");
        case '\n' -> builder.append("\\n");
        case '\r' -> builder.append("\\r");
        case '\t' -> builder.append("\\t");
        default -> {
          if (c < 0x20) {
            builder.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c));
          } else {
            builder.append(c);
          }
        }
      }
    }
    builder.append('"');
  }
}
