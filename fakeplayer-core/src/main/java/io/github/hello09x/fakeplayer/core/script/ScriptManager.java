package io.github.hello09x.fakeplayer.core.script;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.RED;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.audit.AuditLogService;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Loads and runs {@code .fpfunction} files from the plugin's script directory. */
@Singleton
public class ScriptManager {

  private static final long MAX_SCRIPT_FILE_BYTES = 1024L * 1024L;
  private static final int MAX_SCRIPT_ACTIONS = 10_000;

  private final Path scriptsFolder;
  private final Logger log;
  private final ScriptConfig scriptConfig;
  private final Object taskLock = new Object();
  private final Map<Object, TaskHandle> pendingTasks = new IdentityHashMap<>();

  private volatile long generation = 1L;
  private volatile boolean shutdown;

  /** Active script chains per sender; prevents scripts from recursively launching scripts. */
  private final Map<String, Integer> activeScripts = new ConcurrentHashMap<>();

  /** Active runs per script name (all callers); used to enforce trigger concurrency limits. */
  private final Map<String, Integer> activeByScript = new ConcurrentHashMap<>();

  @Inject
  public ScriptManager(ScriptConfig scriptConfig) {
    this.log = Main.getInstance().getLogger();
    this.scriptConfig = scriptConfig;
    this.scriptsFolder = new File(Main.getInstance().getDataFolder(), "script").toPath();
    try {
      Files.createDirectories(scriptsFolder);
    } catch (IOException e) {
      log.log(Level.WARNING, "Failed to create script directory: " + scriptsFolder, e);
    }
  }

  public @NotNull List<String> listScripts() {
    return ScriptFiles.list(scriptsFolder);
  }

  public enum RunStatus {
    STARTED,
    NOT_FOUND,
    IO_ERROR,
    PARSE_ERROR,
    BUSY
  }

  public record RunResult(
      @NotNull RunStatus status,
      @NotNull String name,
      @Nullable ScriptParser.ScriptParseException parseError,
      @Nullable String message) {}

  /** 插件停用时取消所有未执行的 sleep 延迟任务并阻止在途脚本继续执行。 */
  public void shutdown() {
    List<TaskHandle> toCancel;
    synchronized (this.taskLock) {
      if (this.shutdown) {
        return;
      }
      this.shutdown = true;
      this.generation++;
      toCancel = new ArrayList<>(this.pendingTasks.values());
      this.pendingTasks.clear();
      // 已取消的延迟任务不会再执行 continuation，必须同时释放脚本活跃计数
      this.activeScripts.clear();
      this.activeByScript.clear();
    }
    for (var handle : toCancel) {
      try {
        handle.cancel();
      } catch (RuntimeException ignored) {
        // 单个句柄取消失败不影响其余任务清理
      }
    }
  }

  public @NotNull RunResult run(@NotNull CommandSender sender, @NotNull String name) {
    return run(sender, name, true);
  }

  /**
   * 运行脚本，并返回结构化结果，供 HTTP 接口等非聊天调用方使用。
   *
   * @param notifySender 失败时是否向 sender 发送聊天错误提示
   */
  public @NotNull RunResult run(
      @NotNull CommandSender sender, @NotNull String name, boolean notifySender) {
    var result = this.runInternal(sender, name, notifySender, null);
    auditScriptRun(sender, name, result);
    return result;
  }

  private static void auditScriptRun(
      @NotNull CommandSender sender, @NotNull String name, @NotNull RunResult result) {
    var audit = AuditLogService.current();
    if (audit == null) {
      return;
    }
    boolean success = result.status() == RunStatus.STARTED;
    var error =
        success
            ? null
            : String.valueOf(result.parseError() != null ? result.parseError() : result.status());
    audit.recordCommand(sender, "script.run", name, success, error, "/fp script run " + name);
  }

  /**
   * 由触发器自动运行脚本。与手动运行使用相同的文件大小、动作数、命令策略与递归保护，并额外限制同一脚本的并发数。
   *
   * @return {@link RunStatus#BUSY} 表示已达到并发上限，本次未启动
   */
  public @NotNull RunResult runAutomated(
      @NotNull CommandSender sender,
      @NotNull String name,
      int maxConcurrent,
      boolean notifySender) {
    var result = this.runInternal(sender, name, notifySender, Math.max(1, maxConcurrent));
    auditScriptRun(sender, name, result);
    return result;
  }

  private @NotNull RunResult runInternal(
      @NotNull CommandSender sender,
      @NotNull String name,
      boolean notifySender,
      @Nullable Integer maxConcurrent) {
    var file = ScriptFiles.resolve(scriptsFolder, name);
    if (file == null) {
      if (notifySender) {
        sendNotFound(sender, name);
      }
      return new RunResult(RunStatus.NOT_FOUND, name, null, null);
    }

    List<ScriptParser.Action> actions;
    try {
      if (Files.size(file) > MAX_SCRIPT_FILE_BYTES) {
        return ioError(sender, notifySender, name, file, "Script file is too large (limit 1 MiB)");
      }
      var policy = scriptConfig.getPolicy();
      actions = ScriptParser.parse(Files.readAllLines(file, StandardCharsets.UTF_8), policy);
      if (actions.size() > MAX_SCRIPT_ACTIONS) {
        return ioError(
            sender,
            notifySender,
            name,
            file,
            "Too many script actions (limit " + MAX_SCRIPT_ACTIONS + ")");
      }
    } catch (NoSuchFileException e) {
      if (notifySender) {
        sendNotFound(sender, name);
      }
      return new RunResult(RunStatus.NOT_FOUND, name, null, null);
    } catch (IOException e) {
      if (notifySender) {
        LangUtils.send(
            sender,
            translatable(
                "fakeplayer.command.script.error.io",
                RED,
                text(file.getFileName().toString()),
                text(String.valueOf(e.getMessage()))));
      }
      return new RunResult(RunStatus.IO_ERROR, name, null, e.getMessage());
    } catch (ScriptParser.ScriptParseException e) {
      if (notifySender) {
        sendParseError(sender, e);
      }
      return new RunResult(RunStatus.PARSE_ERROR, name, e, null);
    }

    var activeKey = senderKey(sender);
    var scriptKey = scriptName(file).toLowerCase(java.util.Locale.ROOT);
    synchronized (activeByScript) {
      var running = activeByScript.getOrDefault(scriptKey, 0);
      if (maxConcurrent != null && running >= maxConcurrent) {
        return new RunResult(
            RunStatus.BUSY,
            scriptName(file),
            null,
            "Concurrency limit reached (" + maxConcurrent + ")");
      }
      activeByScript.put(scriptKey, running + 1);
    }
    activeScripts.merge(activeKey, 1, Integer::sum);
    try {
      executeFrom(sender, actions, 0, notifySender, this.generation, true, activeKey, scriptKey);
    } catch (RuntimeException e) {
      // executeFrom normally releases in finally; guard against unexpected startup errors
      releaseActive(activeKey, scriptKey);
      throw e;
    }
    return new RunResult(RunStatus.STARTED, scriptName(file), null, null);
  }

  private @NotNull RunResult ioError(
      @NotNull CommandSender sender,
      boolean notifySender,
      @NotNull String name,
      @NotNull Path file,
      @NotNull String reason) {
    if (notifySender) {
      LangUtils.send(
          sender,
          translatable(
              "fakeplayer.command.script.error.io",
              RED,
              text(file.getFileName().toString()),
              text(reason)));
    }
    return new RunResult(RunStatus.IO_ERROR, name, null, reason);
  }

  private static @NotNull String senderKey(@NotNull CommandSender sender) {
    if (sender instanceof org.bukkit.entity.Entity entity) {
      var uuid = entity.getUniqueId();
      if (uuid != null) {
        return uuid.toString();
      }
    }
    return sender.getClass().getName() + ":" + sender.getName();
  }

  static boolean isScriptRunnerCommand(@Nullable String commandLine) {
    var tokens = ScriptCommandPolicy.tokenize(commandLine);
    if (tokens.size() < 3) {
      return false;
    }
    var root = tokens.get(0);
    if (!root.equals("fp")
        && !root.equals("fakeplayer")
        && !root.equals("fpce")
        && !root.equals("fakeplayerce")) {
      return false;
    }
    if (tokens.get(1).equals("script") && tokens.get(2).equals("run")) {
      return true;
    }
    if (tokens.get(1).equals("cmd") && tokens.size() >= 6) {
      var target = tokens.subList(3, tokens.size());
      var targetRoot = target.get(0);
      return (targetRoot.equals("fp")
              || targetRoot.equals("fakeplayer")
              || targetRoot.equals("fpce")
              || targetRoot.equals("fakeplayerce"))
          && target.size() >= 3
          && target.get(1).equals("script")
          && target.get(2).equals("run");
    }
    return false;
  }

  private void releaseActive(@NotNull String key, @NotNull String scriptKey) {
    activeScripts.computeIfPresent(key, (k, count) -> count <= 1 ? null : count - 1);
    synchronized (activeByScript) {
      activeByScript.computeIfPresent(scriptKey, (k, count) -> count <= 1 ? null : count - 1);
    }
  }

  private static @NotNull String scriptName(@NotNull Path file) {
    var fileName = file.getFileName().toString();
    var extension = ScriptFiles.EXTENSION;
    if (fileName.length() >= extension.length()
        && fileName.regionMatches(
            true, fileName.length() - extension.length(), extension, 0, extension.length())) {
      return fileName.substring(0, fileName.length() - extension.length());
    }
    return fileName;
  }

  private void sendNotFound(@NotNull CommandSender sender, @NotNull String name) {
    LangUtils.send(
        sender, translatable("fakeplayer.command.script.error.not-found", RED, text(name)));
  }

  private void sendParseError(
      @NotNull CommandSender sender, @NotNull ScriptParser.ScriptParseException e) {
    var key =
        switch (e.type()) {
          case INVALID_SLEEP -> "fakeplayer.command.script.error.invalid-sleep";
          case COMMAND_DISABLED -> "fakeplayer.command.script.error.command-disabled";
          case NOT_MCFUNCTION -> "fakeplayer.command.script.error.not-mcfunction";
        };
    LangUtils.send(
        sender, translatable(key, RED, text(String.valueOf(e.lineNumber())), text(e.argument())));
  }

  private void sendCommandDisabled(
      @NotNull CommandSender sender, int lineNumber, @NotNull String command) {
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.script.error.command-disabled",
            RED,
            text(String.valueOf(lineNumber)),
            text(command)));
  }

  private void executeFrom(
      @NotNull CommandSender sender,
      @NotNull List<ScriptParser.Action> actions,
      int startIndex,
      boolean notifySender,
      long expectedGeneration,
      boolean allowThreadHop,
      @NotNull String activeKey,
      @NotNull String scriptKey) {
    var plugin = Main.getInstance();
    var keepActive = false;
    try {
      if (!isActive(plugin, expectedGeneration)) {
        return;
      }
      if (sender instanceof Player player) {
        if (!player.isOnline()) {
          return;
        }
        if (!isOnOwnerThread(player)) {
          // Player sender 的命令必须回到其所属实体/区域线程执行, 避免在全局线程跨线程读写玩家状态
          if (allowThreadHop
              && runOnOwner(
                  plugin,
                  player,
                  () ->
                      executeFrom(
                          sender,
                          actions,
                          startIndex,
                          notifySender,
                          expectedGeneration,
                          false,
                          activeKey,
                          scriptKey))) {
            keepActive = true;
          }
          return;
        }
      }

      var index = startIndex;
      while (index < actions.size()) {
        if (!isActive(plugin, expectedGeneration)) {
          return;
        }
        if (sender instanceof Player player && !player.isOnline()) {
          return;
        }
        var action = actions.get(index++);
        if (action instanceof ScriptParser.Sleep sleep) {
          if (sleep.ticks() > 0) {
            var next = index;
            if (scheduleDelayed(
                sender,
                sleep.ticks(),
                () ->
                    executeFrom(
                        sender,
                        actions,
                        next,
                        notifySender,
                        expectedGeneration,
                        true,
                        activeKey,
                        scriptKey))) {
              keepActive = true;
            }
            return;
          }
          continue;
        }

        var command = (ScriptParser.RunCommand) action;
        var policy = scriptConfig.getPolicy();
        if (!policy.isScriptLineAllowed(sender, command.command())) {
          if (notifySender) {
            sendCommandDisabled(
                sender, command.lineNumber(), ScriptParser.describeCommand(command.command()));
          }
          return;
        }
        if (isScriptRunnerCommand(command.command())
            && activeScripts.getOrDefault(activeKey, 0) > 0) {
          if (notifySender) {
            sendDispatchError(sender, command, "Recursive script execution is not allowed");
          }
          return;
        }
        try {
          if (!Bukkit.getServer().dispatchCommand(sender, command.command())) {
            if (notifySender) {
              sendDispatchError(sender, command, command.command());
            }
          }
        } catch (Exception e) {
          log.log(Level.WARNING, "Failed to execute script command: " + command.command(), e);
          if (notifySender) {
            sendDispatchError(sender, command, String.valueOf(e.getMessage()));
          }
        }
      }
    } finally {
      if (!keepActive) {
        releaseActive(activeKey, scriptKey);
      }
    }
  }

  private static boolean isOnOwnerThread(@NotNull Player player) {
    return Platforms.current().isSpigot()
        ? Bukkit.isPrimaryThread()
        : Bukkit.isOwnedByCurrentRegion(player);
  }

  private boolean isActive(@NotNull Main plugin, long expectedGeneration) {
    return !this.shutdown && this.generation == expectedGeneration && plugin.isEnabled();
  }

  private boolean scheduleDelayed(
      @NotNull CommandSender sender, long delayTicks, @NotNull Runnable continuation) {
    var plugin = Main.getInstance();
    Object token = new Object();
    synchronized (this.taskLock) {
      if (this.shutdown) {
        return false;
      }
      TaskHandle handle =
          sender instanceof Entity entity
              ? Schedulers.entityLater(plugin, entity, delayTicks, wrap(token, continuation))
              : Schedulers.globalLater(plugin, delayTicks, wrap(token, continuation));
      if (handle == null) {
        // 实体已被移除或调度失败, 直接终止该脚本后续步骤
        return false;
      }
      if (this.shutdown) {
        handle.cancel();
        return false;
      }
      this.pendingTasks.put(token, handle);
      return true;
    }
  }

  private boolean runOnOwner(
      @NotNull Main plugin, @NotNull Player player, @NotNull Runnable continuation) {
    Object token = new Object();
    synchronized (this.taskLock) {
      if (this.shutdown) {
        return false;
      }
      var handle = Schedulers.runFor(plugin, player, wrap(token, continuation));
      if (this.shutdown) {
        handle.cancel();
        return false;
      }
      this.pendingTasks.put(token, handle);
      return true;
    }
  }

  private @NotNull Runnable wrap(@NotNull Object token, @NotNull Runnable continuation) {
    return () -> {
      synchronized (this.taskLock) {
        if (this.shutdown || this.pendingTasks.remove(token) == null) {
          return;
        }
      }
      continuation.run();
    };
  }

  private void sendDispatchError(
      @NotNull CommandSender sender,
      @NotNull ScriptParser.RunCommand command,
      @NotNull String reason) {
    LangUtils.send(
        sender,
        translatable(
            "fakeplayer.command.script.error.dispatch",
            RED,
            text(String.valueOf(command.lineNumber())),
            text(reason)));
  }
}
