package io.github.hello09x.fakeplayer.core.manager.naming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerProfileRepository;
import io.github.hello09x.fakeplayer.core.repository.UsedIdRepository;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

class NameManagerSequenceTest {

  @TempDir Path tempDir;

  private FakeplayerConfig config;
  private FakeplayerProfileRepository profileRepository;

  @BeforeEach
  void setup() throws Exception {
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("NameManagerSequenceTest"));
    when(main.getDataFolder()).thenReturn(tempDir.toFile());
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);

    config = mock(FakeplayerConfig.class);
    when(config.getMaxSpawnLimit()).thenReturn(100);
    when(config.getNameTemplate()).thenReturn("Bot");
    when(config.getNamePrefix()).thenReturn("");
    when(config.getNameSuffix()).thenReturn("");
    when(config.getNamePattern()).thenReturn(Pattern.compile("^[A-Za-z0-9_]{3,16}$"));
    when(config.getNamePoolEnglishCommon()).thenReturn(List.of());
    when(config.getNamePoolEnglishNormal()).thenReturn(List.of());
    when(config.getNamePoolEnglishRare()).thenReturn(List.of());
    when(config.getNamePoolChineseCommon()).thenReturn(List.of());
    when(config.getNamePoolChineseNormal()).thenReturn(List.of());
    when(config.getNamePoolChineseRare()).thenReturn(List.of());

    profileRepository = mock(FakeplayerProfileRepository.class);
  }

  private NameManager newNameManager() throws Exception {
    // 测试运行类路径不含 compileOnly 的 commons-io, 用 Objenesis 跳过构造器中的文件 IO 后注入字段
    var nm =
        Mockito.mock(
            NameManager.class, Mockito.withSettings().defaultAnswer(Mockito.CALLS_REAL_METHODS));
    setField(nm, "legacyUsedIdRepository", mock(UsedIdRepository.class));
    setField(nm, "profileRepository", profileRepository);
    setField(nm, "config", config);
    setField(nm, "nameSources", new java.util.concurrent.ConcurrentHashMap<String, NameSource>());
    setField(
        nm,
        "boundUuidCache",
        com.google.common.cache.CacheBuilder.newBuilder().maximumSize(1000).build());
    setField(nm, "serverId", "test-server-id");
    return nm;
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field f = NameManager.class.getDeclaredField(name);
    f.setAccessible(true);
    f.set(target, value);
  }

  private MockedStatic<Bukkit> stubBukkit(AtomicBoolean templateNamesTaken) {
    MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
    Player onlinePlayer = mock(Player.class);
    OfflinePlayer offline = mock(OfflinePlayer.class);
    when(offline.hasPlayedBefore()).thenReturn(false);
    bukkit.when(() -> Bukkit.getOfflinePlayer(any(java.util.UUID.class))).thenReturn(offline);
    bukkit
        .when(() -> Bukkit.getPlayerExact(anyString()))
        .thenAnswer(
            inv -> {
              String name = inv.getArgument(0);
              return templateNamesTaken.get() && name.startsWith("Bot_") ? onlinePlayer : null;
            });
    return bukkit;
  }

  private static CommandSender sender() {
    CommandSender s = mock(CommandSender.class);
    when(s.getName()).thenReturn("Steve");
    return s;
  }

  @Test
  void nameSourceRejectsNegativePushAndDeduplicates() {
    var ns = new NameSource(2);
    assertEquals(0, ns.pop());
    assertEquals(1, ns.pop());
    assertEquals(2, ns.pop());

    ns.push(-1);
    ns.push(-50);
    ns.push(999);
    ns.push(2);
    ns.push(2);

    assertEquals(2, ns.pop(), "negative or out-of-capacity values must never be popped");
    assertEquals(3, ns.pop());
  }

  @Test
  void unusedSequenceNumbersAreReturnedWhenAllCandidatesTaken() throws Exception {
    var nm = newNameManager();
    var allTaken = new AtomicBoolean(true);
    try (MockedStatic<Bukkit> bukkit = stubBukkit(allTaken)) {
      CommandSender creator = sender();
      var fallback = nm.getRegularName(creator);
      assertEquals("random", fallback.group(), "all Bot_* taken should fall back to random name");

      // 第二次让 Bot_1 空闲: 若第一次 pop 出的 0..9 已归还池, 这次应当重新拿到序号 0 (Bot_1)
      allTaken.set(false);
      var next = nm.getRegularName(creator);
      assertEquals(0, next.sequence(), "leaked sequence numbers were not returned to NameSource");
      assertEquals("Bot_1", next.name());
    }
  }

  @Test
  void budgetExhaustionAlsoReturnsPoppedSequence() throws Exception {
    var nm = newNameManager();
    var allTaken = new AtomicBoolean(false);
    when(config.getNameSuffix()).thenReturn("_abcdefghijklm"); // 14 字符, budget=16-2-14=0
    try (MockedStatic<Bukkit> bukkit = stubBukkit(allTaken)) {
      CommandSender creator = sender();
      nm.getRegularName(creator); // 走 budget<=0 break 分支, 最终落 random

      when(config.getNameSuffix()).thenReturn("");
      var next = nm.getRegularName(creator);
      assertEquals(0, next.sequence(), "sequence popped before budget break must be returned");
    }
  }

  @Test
  void unregisterDoesNotReturnPlaceholderZeroIntoSameNamedTemplateSource() throws Exception {
    when(config.getNameTemplate()).thenReturn("pool");
    var nm = newNameManager();
    var allTaken = new AtomicBoolean(false);
    try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
      OfflinePlayer offline = mock(OfflinePlayer.class);
      when(offline.hasPlayedBefore()).thenReturn(false);
      bukkit.when(() -> Bukkit.getOfflinePlayer(any(java.util.UUID.class))).thenReturn(offline);
      bukkit.when(() -> Bukkit.getPlayerExact(anyString())).thenReturn(null);

      CommandSender creator = sender();
      var firstTemplate = nm.getRegularName(creator);
      assertEquals("pool", firstTemplate.group());
      assertEquals(0, firstTemplate.sequence());

      // 模拟一个非模板 pool 假人被移除: 其 sequence=0 是占位值, 不能归还到 nameSources["pool"]
      nm.unregister(new SequenceName("pool", 0, java.util.UUID.randomUUID(), "otherpool"));
      nm.unregister("pool", -3);

      var secondTemplate = nm.getRegularName(creator);
      assertEquals(1, secondTemplate.sequence(), "live template slot 0 must not be returned again");
    }
  }

  @Test
  void namePoolInstanceIsCachedAndRebuiltOnConfigChange() throws Exception {
    when(config.isNamePoolEnabled()).thenReturn(true);
    when(config.getNamePoolChineseRatio()).thenReturn(0);
    when(config.getNamePoolCommonWeight()).thenReturn(1D);
    when(config.getNamePoolNormalWeight()).thenReturn(0D);
    when(config.getNamePoolRareWeight()).thenReturn(0D);
    when(config.getNamePoolEnglishCommon()).thenReturn(List.of("alphaone"));

    var nm = newNameManager();
    try (MockedStatic<Bukkit> bukkit = stubBukkit(new AtomicBoolean(false));
        MockedStatic<NamePool> pools = mockStatic(NamePool.class, Mockito.CALLS_REAL_METHODS)) {
      CommandSender creator = sender();
      for (int i = 0; i < 6; i++) {
        var sn = nm.getRegularName(creator);
        assertEquals("pool", sn.group());
      }
      pools.verify(() -> NamePool.fromConfig(any()), Mockito.times(1));

      when(config.getNamePoolEnglishCommon()).thenReturn(List.of("betatwo"));
      nm.getRegularName(creator);
      pools.verify(() -> NamePool.fromConfig(any()), Mockito.times(2));
      assertNotEquals(null, nm.getRegularName(creator));
    }
  }
}
