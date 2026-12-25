package io.github.hello09x.fakeplayer.core.script;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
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
    var fileName = hasScriptExtension(trimmed) ? trimmed : trimmed + EXTENSION;

    var normalizedFolder = folder.toAbsolutePath().normalize();
    var path = normalizedFolder.resolve(fileName).normalize();
    if (!normalizedFolder.equals(path.getParent())) {
      return null;
    }
    if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
      return path;
    }

    // list() 对扩展名大小写不敏感, 这里也按不区分大小写的文件名兜底, 保证列出的脚本能被运行;
    // 仅在精确路径未命中时才扫描目录, 正常路径不产生额外 I/O。
    try (var stream = Files.newDirectoryStream(folder)) {
      Path best = null;
      for (var entry : stream) {
        var entryName = entry.getFileName().toString();
        if (!entryName.equalsIgnoreCase(fileName)) {
          continue;
        }
        if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
          continue;
        }
        if (best == null || entryName.compareTo(best.getFileName().toString()) < 0) {
          best = entry;
        }
      }
      if (best == null) {
        return null;
      }
      var resolved = best.toAbsolutePath().normalize();
      return normalizedFolder.equals(resolved.getParent()) ? resolved : null;
    } catch (IOException | DirectoryIteratorException e) {
      return null;
    }
  }

  public static @NotNull List<String> list(@NotNull Path folder) {
    if (!Files.isDirectory(folder)) {
      return List.of();
    }
    var names = new ArrayList<String>();
    try (var stream = Files.newDirectoryStream(folder)) {
      for (var entry : stream) {
        if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
          continue;
        }
        var fileName = entry.getFileName().toString();
        if (hasScriptExtension(fileName)) {
          names.add(fileName.substring(0, fileName.length() - EXTENSION.length()));
        }
      }
    } catch (IOException | DirectoryIteratorException e) {
      // 目录迭代过程中的延迟 I/O 错误也会被包装成 DirectoryIteratorException, 同样按读取失败处理
      return List.of();
    }
    names.sort(String.CASE_INSENSITIVE_ORDER);
    return List.copyOf(names);
  }

  private static boolean hasScriptExtension(@NotNull String fileName) {
    return fileName.length() >= EXTENSION.length()
        && fileName.regionMatches(
            true, fileName.length() - EXTENSION.length(), EXTENSION, 0, EXTENSION.length());
  }
}
