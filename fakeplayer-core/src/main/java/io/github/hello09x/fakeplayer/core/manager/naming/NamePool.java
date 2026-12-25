package io.github.hello09x.fakeplayer.core.manager.naming;

import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 内置中英双语名字池，按语言比例与等级权重随机抽取。
 *
 * <p>内置词表在代码中维护，配置里的名字列表会追加到对应语言和等级。
 */
public final class NamePool {

  public enum Language {
    CHINESE,
    ENGLISH
  }

  public enum Tier {
    COMMON,
    NORMAL,
    RARE
  }

  public record Entry(@NotNull String name, @NotNull Language language, @NotNull Tier tier) {}

  private static final List<String> BUILTIN_CHINESE_COMMON =
      List.of(
          "xiaoming",
          "xiaohong",
          "xiaohua",
          "xiaogang",
          "xiaoli",
          "xiaowang",
          "xiaozhang",
          "xiaochen",
          "xiaohei",
          "xiaobai",
          "xiaolan",
          "xiaoyu",
          "xiaofeng",
          "xiaoyang",
          "xiaoxue",
          "xiaotian");

  private static final List<String> BUILTIN_CHINESE_NORMAL =
      List.of(
          "chenmo",
          "moyu",
          "qingfeng",
          "mingyue",
          "xingchen",
          "liuxing",
          "yuncang",
          "shanhai",
          "jianghu",
          "guyu",
          "changan",
          "linfeng",
          "feiyu",
          "yuxuan",
          "ziyan",
          "ruoxi");

  private static final List<String> BUILTIN_CHINESE_RARE =
      List.of(
          "xiaoyaojianke",
          "baiyunpiaopiao",
          "yijianqingfeng",
          "xinghewanli",
          "yinghuachun",
          "qiufengluoye",
          "tingyuxuan",
          "zhulinfeng",
          "xueshanfeihu",
          "qingshanlvshui",
          "mingyueqingfeng",
          "xingkongzhimeng",
          "menglihuakai",
          "shiguangrumeng",
          "yunhaiyousheng",
          "wanliqingfeng");

  private static final List<String> BUILTIN_ENGLISH_COMMON =
      List.of(
          "alex", "steve", "emma", "olivia", "liam", "noah", "ava", "lucas", "mia", "ethan",
          "sophia", "james", "lily", "leo", "max", "sam");

  private static final List<String> BUILTIN_ENGLISH_NORMAL =
      List.of(
          "finn", "zoe", "nora", "owen", "ruby", "jack", "rose", "evan", "chloe", "ryan", "grace",
          "adam", "iris", "toby", "nina", "hayden");

  private static final List<String> BUILTIN_ENGLISH_RARE =
      List.of(
          "wanderer",
          "starlight",
          "moonlight",
          "cloudwalker",
          "swiftblade",
          "nightwatch",
          "ironwood",
          "stormborn",
          "silverwing",
          "frostbane",
          "quasar",
          "lumen",
          "echoes",
          "pixelpioneer",
          "blockbuilder",
          "skyward");

  private static final List<Entry> BUILT_IN_ENTRIES = buildBuiltInEntries();

  private record Group(@NotNull List<Entry> entries, double totalWeight) {}

  private final List<Entry> entries;
  private final Map<Language, Group> groups;
  private final double chineseRatio;
  private final double[] tierWeights;

  public NamePool(
      @NotNull List<Entry> entries,
      double chineseRatio,
      double commonWeight,
      double normalWeight,
      double rareWeight) {
    if (entries.isEmpty()) {
      throw new IllegalArgumentException("entries cannot be empty");
    }
    this.entries = List.copyOf(entries);
    this.chineseRatio = Math.max(0D, Math.min(1D, chineseRatio));
    this.tierWeights =
        new double[] {
          Math.max(0D, commonWeight), Math.max(0D, normalWeight), Math.max(0D, rareWeight)
        };
    // 按语言预分组并预计算总权重: next() 在命名重试循环中可能被调用几十次,
    // 避免每次都 stream 过滤重建列表并重复遍历求和。
    var chinese = new ArrayList<Entry>();
    var english = new ArrayList<Entry>();
    for (var entry : this.entries) {
      (entry.language() == Language.CHINESE ? chinese : english).add(entry);
    }
    this.groups =
        Map.of(
            Language.CHINESE,
            new Group(List.copyOf(chinese), totalWeight(chinese)),
            Language.ENGLISH,
            new Group(List.copyOf(english), totalWeight(english)));
  }

  public static @NotNull List<Entry> builtInEntries() {
    return BUILT_IN_ENTRIES;
  }

  private static List<Entry> buildBuiltInEntries() {
    var entries = new ArrayList<Entry>();
    var seen = new HashSet<String>();
    addBuiltIn(entries, seen, BUILTIN_CHINESE_COMMON, Language.CHINESE, Tier.COMMON);
    addBuiltIn(entries, seen, BUILTIN_CHINESE_NORMAL, Language.CHINESE, Tier.NORMAL);
    addBuiltIn(entries, seen, BUILTIN_CHINESE_RARE, Language.CHINESE, Tier.RARE);
    addBuiltIn(entries, seen, BUILTIN_ENGLISH_COMMON, Language.ENGLISH, Tier.COMMON);
    addBuiltIn(entries, seen, BUILTIN_ENGLISH_NORMAL, Language.ENGLISH, Tier.NORMAL);
    addBuiltIn(entries, seen, BUILTIN_ENGLISH_RARE, Language.ENGLISH, Tier.RARE);
    return List.copyOf(entries);
  }

  public static @NotNull NamePool fromConfig(@NotNull FakeplayerConfig config) {
    var entries = new ArrayList<>(BUILT_IN_ENTRIES);
    var seen = new HashSet<String>();
    for (var entry : entries) {
      seen.add(key(entry.name()));
    }
    addCustom(entries, seen, config.getNamePoolChineseCommon(), Language.CHINESE, Tier.COMMON);
    addCustom(entries, seen, config.getNamePoolChineseNormal(), Language.CHINESE, Tier.NORMAL);
    addCustom(entries, seen, config.getNamePoolChineseRare(), Language.CHINESE, Tier.RARE);
    addCustom(entries, seen, config.getNamePoolEnglishCommon(), Language.ENGLISH, Tier.COMMON);
    addCustom(entries, seen, config.getNamePoolEnglishNormal(), Language.ENGLISH, Tier.NORMAL);
    addCustom(entries, seen, config.getNamePoolEnglishRare(), Language.ENGLISH, Tier.RARE);
    return new NamePool(
        entries,
        config.getNamePoolChineseRatio() / 100D,
        config.getNamePoolCommonWeight(),
        config.getNamePoolNormalWeight(),
        config.getNamePoolRareWeight());
  }

  private static void addBuiltIn(
      List<Entry> entries, Set<String> seen, List<String> names, Language language, Tier tier) {
    for (var name : names) {
      entries.add(new Entry(name, language, tier));
      seen.add(key(name));
    }
  }

  private static void addCustom(
      List<Entry> entries, Set<String> seen, List<String> names, Language language, Tier tier) {
    if (names == null) {
      return;
    }
    for (var name : names) {
      if (name == null) {
        continue;
      }
      var trimmed = name.trim();
      if (trimmed.isEmpty() || !seen.add(key(trimmed))) {
        continue;
      }
      entries.add(new Entry(trimmed, language, tier));
    }
  }

  private static String key(String name) {
    return name.toLowerCase(Locale.ROOT);
  }

  public int size() {
    return entries.size();
  }

  public @Nullable String next(@NotNull Random random) {
    var chooseChinese = random.nextDouble() < chineseRatio;
    var primary = chooseChinese ? Language.CHINESE : Language.ENGLISH;
    var fallback = chooseChinese ? Language.ENGLISH : Language.CHINESE;
    var chosen = pick(groups.get(primary), random);
    if (chosen != null) {
      return chosen;
    }
    return pick(groups.get(fallback), random);
  }

  private double totalWeight(@NotNull List<Entry> candidates) {
    var total = 0D;
    for (var entry : candidates) {
      total += tierWeight(entry.tier());
    }
    return total;
  }

  private @Nullable String pick(@NotNull Group group, @NotNull Random random) {
    if (group.totalWeight() <= 0) {
      return null;
    }
    var roll = random.nextDouble() * group.totalWeight();
    var accumulated = 0D;
    for (var entry : group.entries()) {
      accumulated += tierWeight(entry.tier());
      if (roll < accumulated) {
        return entry.name();
      }
    }
    return group.entries().get(group.entries().size() - 1).name();
  }

  private double tierWeight(Tier tier) {
    return switch (tier) {
      case COMMON -> tierWeights[0];
      case NORMAL -> tierWeights[1];
      case RARE -> tierWeights[2];
    };
  }
}
