package io.github.hello09x.fakeplayer.core.script;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Parses {@code .fpfunction} scripts.
 *
 * <p>{@link #parse(List)} keeps the strict legacy behaviour (only {@code sleep} and {@code
 * fp}/{@code fakeplayer}); {@link #parse(List, ScriptCommandPolicy)} additionally allows commands
 * permitted by {@code script.yml}.
 */
public final class ScriptParser {

  private ScriptParser() {}

  public sealed interface Action permits RunCommand, Sleep {

    int lineNumber();
  }

  public record RunCommand(int lineNumber, @NotNull String command) implements Action {}

  public record Sleep(int lineNumber, long ticks) implements Action {}

  public enum ErrorType {
    NOT_MCFUNCTION,
    COMMAND_DISABLED,
    INVALID_SLEEP
  }

  public static final class ScriptParseException extends Exception {

    private final ErrorType type;
    private final int lineNumber;
    private final String argument;

    public ScriptParseException(ErrorType type, int lineNumber, String argument) {
      super(type + " at line " + lineNumber + ": " + argument);
      this.type = type;
      this.lineNumber = lineNumber;
      this.argument = argument;
    }

    public ErrorType type() {
      return type;
    }

    public int lineNumber() {
      return lineNumber;
    }

    public String argument() {
      return argument;
    }
  }

  /** Strict parser: only {@code sleep} and {@code fp}/{@code fakeplayer} are accepted. */
  public static @NotNull List<Action> parse(@NotNull List<String> lines)
      throws ScriptParseException {
    return parseInternal(lines, null);
  }

  /** Policy-aware parser used by the plugin; rejected commands fail before any line is executed. */
  public static @NotNull List<Action> parse(
      @NotNull List<String> lines, @NotNull ScriptCommandPolicy policy)
      throws ScriptParseException {
    return parseInternal(lines, policy);
  }

  private static @NotNull List<Action> parseInternal(
      @NotNull List<String> lines, @Nullable ScriptCommandPolicy policy)
      throws ScriptParseException {
    var actions = new ArrayList<Action>();
    for (int i = 0; i < lines.size(); i++) {
      var lineNumber = i + 1;
      var line = lines.get(i);
      if (i == 0 && line.startsWith("\uFEFF")) {
        line = line.substring(1);
      }
      line = line.trim();
      if (line.isEmpty() || line.startsWith("#")) {
        continue;
      }
      if (line.startsWith("/")) {
        line = line.substring(1).trim();
      }
      if (line.isEmpty()) {
        continue;
      }

      var parts = line.split("\\s+", 2);
      var name = parts[0].toLowerCase(Locale.ROOT);
      var rest = parts.length > 1 ? parts[1].trim() : "";
      switch (name) {
        case "sleep" -> {
          var ticks = parseSleepTicks(rest);
          if (ticks < 0) {
            throw new ScriptParseException(ErrorType.INVALID_SLEEP, lineNumber, rest);
          }
          actions.add(new Sleep(lineNumber, ticks));
        }
        case "fp", "fakeplayer" -> {
          var command = rest.isEmpty() ? name : name + " " + rest;
          if (policy != null && !policy.isScriptLineAllowed(command)) {
            throw new ScriptParseException(
                ErrorType.COMMAND_DISABLED, lineNumber, describeCommand(command));
          }
          actions.add(new RunCommand(lineNumber, command));
        }
        default -> {
          if (policy == null) {
            throw new ScriptParseException(ErrorType.NOT_MCFUNCTION, lineNumber, parts[0]);
          }
          if (!policy.isScriptLineAllowed(line)) {
            throw new ScriptParseException(
                ErrorType.COMMAND_DISABLED, lineNumber, describeCommand(line));
          }
          actions.add(new RunCommand(lineNumber, line));
        }
      }
    }
    return List.copyOf(actions);
  }

  static @NotNull String describeCommand(@NotNull String commandLine) {
    var tokens = ScriptCommandPolicy.tokenize(commandLine);
    if (tokens.isEmpty()) {
      return commandLine;
    }
    var root = tokens.get(0);
    if ((root.equals("fp") || root.equals("fakeplayer"))
        && tokens.size() >= 2
        && tokens.get(1).equals("cmd")) {
      return root + " cmd";
    }
    return root;
  }

  /** Returns the delay in ticks, or {@code -1} if the argument is invalid. */
  private static long parseSleepTicks(@NotNull String argument) {
    var value = argument.trim().toLowerCase(Locale.ROOT);
    if (value.isEmpty()) {
      return -1;
    }

    var multiplier = 1L;
    if (value.endsWith("s")) {
      multiplier = 20L;
      value = value.substring(0, value.length() - 1);
    } else if (value.endsWith("t")) {
      value = value.substring(0, value.length() - 1);
    }
    if (value.isEmpty()) {
      return -1;
    }
    for (int i = 0; i < value.length(); i++) {
      var c = value.charAt(i);
      if (c < '0' || c > '9') {
        return -1;
      }
    }
    try {
      return Math.multiplyExact(Long.parseLong(value), multiplier);
    } catch (NumberFormatException | ArithmeticException e) {
      return -1;
    }
  }
}
