package io.github.hello09x.fakeplayer.core.script;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.RED;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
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

  /** Active script chains per sender; prevents scripts from recursively launching scripts. */
  private final Map<String, Integer> activeScripts = new ConcurrentHashMap<>();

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
    PARSE_ERROR
  }

  public record RunResult(
      @NotNull RunStatus status,
      @NotNull String name,
      @Nullable ScriptParser.ScriptParseException parseError,
      @Nullable String message) {}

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
    activeScripts.merge(activeKey, 1, Integer::sum);
    executeFrom(sender, actions, 0, activeKey);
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
      return entity.getUniqueId().toString();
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

  private void releaseActive(@NotNull String key) {
    activeScripts.computeIfPresent(key, (k, count) -> count <= 1 ? null : count - 1);
  }

  private static @NotNull String scriptName(@NotNull Path file) {
    var fileName = file.getFileName().toString();
    var extension = ScriptFiles.EXTENSION;
    if (fileName.toLowerCase(java.util.Locale.ROOT).endsWith(extension)) {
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
      @NotNull String activeKey) {
    var index = startIndex;
    var keepActive = false;
    try {
      while (index < actions.size()) {
        if (sender instanceof Player player && !player.isOnline()) {
          return;
        }
        var action = actions.get(index++);
        if (action instanceof ScriptParser.Sleep sleep) {
          if (sleep.ticks() > 0) {
            var next = index;
            Schedulers.globalLater(
                Main.getInstance(),
                sleep.ticks(),
                () -> executeFrom(sender, actions, next, activeKey));
            keepActive = true;
            return;
          }
          continue;
        }

        var command = (ScriptParser.RunCommand) action;
        var policy = scriptConfig.getPolicy();
        if (!policy.isScriptLineAllowed(command.command())) {
          sendCommandDisabled(
              sender, command.lineNumber(), ScriptParser.describeCommand(command.command()));
          return;
        }
        if (isScriptRunnerCommand(command.command())
            && activeScripts.getOrDefault(activeKey, 0) > 0) {
          sendDispatchError(sender, command, "Recursive script execution is not allowed");
          return;
        }
        try {
          if (!Bukkit.getServer().dispatchCommand(sender, command.command())) {
            sendDispatchError(sender, command, command.command());
          }
        } catch (Exception e) {
          log.log(Level.WARNING, "Failed to execute script command: " + command.command(), e);
          sendDispatchError(sender, command, String.valueOf(e.getMessage()));
        }
      }
    } finally {
      if (!keepActive) {
        releaseActive(activeKey);
      }
    }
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
