package net.minecraft.nbt;

/**
 * 测试用最小 stub: 模拟 TagParser.parse(String)。
 *
 * <p>以 {@code {} 开头返回 CompoundTag (合法 compound), 否则返回一个非 CompoundTag 对象,
 * 用来模拟 "[1,2,3]" / "123" 这类能解析但不是 compound 的 SNBT。
 */
public final class TagParser {

  public static Object parse(String snbt) {
    if (snbt != null && snbt.trim().startsWith("{")) {
      return new CompoundTag();
    }
    // 非 compound 的合法标签, 用字符串模拟 (只要不是 CompoundTag 实例即可)
    return "non-compound-tag";
  }
}
