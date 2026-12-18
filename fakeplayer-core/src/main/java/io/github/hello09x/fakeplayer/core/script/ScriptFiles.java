package io.github.hello09x.fakeplayer.core.script;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Resolves and lists script files living directly inside the script directory. */
public final class ScriptFiles {

  public static final String EXTENSION = ".fpfunction";

  private ScriptFiles() {}

  public static @Nullable Path resolve(@NotNull Path folder, @NotNull String name) {
    var trimmed = name.trim();
    if (trimmed.isEmpty()
        || trimmed.indexOf('/') >= 0
        || trimmed.indexOf('\\') >= 0
        || trimmed.contains("..")) {
      return null;
    }
    if (!trimmed.toLowerCase(Locale.ROOT).endsWith(EXTENSION)) {
      trimmed = trimmed + EXTENSION;
    }

    var normalizedFolder = folder.toAbsolutePath().normalize();
    var path = normalizedFolder.resolve(trimmed).normalize();
    if (!normalizedFolder.equals(path.getParent())) {
      return null;
    }
    if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
      return null;
    }
    return path;
  }

  public static @NotNull List<String> list(@NotNull Path folder) {
    if (!Files.isDirectory(folder)) {
      return List.of();
    }
    try (var stream = Files.list(folder)) {
      return stream
          .filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
          .map(p -> p.getFileName().toString())
          .filter(n -> n.toLowerCase(Locale.ROOT).endsWith(EXTENSION))
          .map(n -> n.substring(0, n.length() - EXTENSION.length()))
          .sorted(String.CASE_INSENSITIVE_ORDER)
          .toList();
    } catch (IOException e) {
      return List.of();
    }
  }
}
