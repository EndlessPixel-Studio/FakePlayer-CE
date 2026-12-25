package io.github.hello09x.fakeplayer.core.script;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScriptFilesTest {

  @Test
  void resolvesNamesWithAndWithoutExtension(@TempDir Path folder) throws Exception {
    var file = Files.writeString(folder.resolve("demo.fpfunction"), "fp list");

    assertEquals(file, ScriptFiles.resolve(folder, "demo"));
    assertEquals(file, ScriptFiles.resolve(folder, "demo.fpfunction"));
    assertEquals(file, ScriptFiles.resolve(folder, "  demo  "));
  }

  @Test
  void rejectsPathTraversalAndMissingFiles(@TempDir Path folder) throws Exception {
    Files.writeString(folder.resolve("demo.fpfunction"), "fp list");

    assertNull(ScriptFiles.resolve(folder, ""));
    assertNull(ScriptFiles.resolve(folder, "../demo"));
    assertNull(ScriptFiles.resolve(folder, "sub/demo"));
    assertNull(ScriptFiles.resolve(folder, "sub\\demo"));
    assertNull(ScriptFiles.resolve(folder, "missing"));
    assertNotNull(ScriptFiles.resolve(folder, "demo"));
  }

  @Test
  void allowsDotsInsideScriptNames(@TempDir Path folder) throws Exception {
    var file = Files.writeString(folder.resolve("my..script.fpfunction"), "fp list");
    assertEquals(file, ScriptFiles.resolve(folder, "my..script"));
  }

  @Test
  void listsOnlyDirectScriptFiles(@TempDir Path folder) throws Exception {
    Files.writeString(folder.resolve("b.fpfunction"), "fp list");
    Files.writeString(folder.resolve("A.fpfunction"), "fp list");
    Files.writeString(folder.resolve("ignore.txt"), "fp list");
    Files.createDirectory(folder.resolve("nested.fpfunction"));

    assertEquals(List.of("A", "b"), ScriptFiles.list(folder));
    assertEquals(List.of(), ScriptFiles.list(folder.resolve("absent")));
  }
}
