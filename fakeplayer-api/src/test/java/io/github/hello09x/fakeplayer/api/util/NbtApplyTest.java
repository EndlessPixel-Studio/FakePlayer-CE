package io.github.hello09x.fakeplayer.api.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NbtApplyTest {

  @Test
  void acceptsCompound() {
    assertDoesNotThrow(() -> NbtApply.validate("{Health:20b}"));
  }

  @Test
  void blankIsAllowed() {
    assertDoesNotThrow(() -> NbtApply.validate(""));
    assertDoesNotThrow(() -> NbtApply.validate("   "));
  }

  @Test
  void rejectsNonCompoundList() {
    // 列表能解析但不是 compound, 必须在命令校验阶段就被拦下,
    // 而不是等到生成时 merge 才抛 "SNBT 必须是一个 compound"
    var error = assertThrows(IllegalArgumentException.class, () -> NbtApply.validate("[1,2,3]"));
    assertTrue(error.getMessage().contains("compound"), error.getMessage());
  }

  @Test
  void rejectsNonCompoundScalar() {
    var error = assertThrows(IllegalArgumentException.class, () -> NbtApply.validate("123"));
    assertTrue(error.getMessage().contains("compound"), error.getMessage());
  }
}
