package io.github.hello09x.fakeplayer.core.manager.naming;

import static net.kyori.adventure.text.Component.text;
import static net.kyori.adventure.text.Component.translatable;
import static net.kyori.adventure.text.format.NamedTextColor.*;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.command.Permission;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.naming.exception.IllegalCustomNameException;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerProfileRepository;
import io.github.hello09x.fakeplayer.core.repository.UsedIdRepository;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.StringUtils;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Singleton
public class NameManager {

  private static final Logger log = Main.getInstance().getLogger();
  private static final int MAX_LENGTH = 16; // mojang required
  private static final int MIN_LENGTH = 3; // mojang required

  private final UsedIdRepository legacyUsedIdRepository;
  private final FakeplayerProfileRepository profileRepository;
  private final FakeplayerConfig config;
  private final Map<String, NameSource> nameSources = new ConcurrentHashMap<>();

  /** 名称 -> 已绑定 UUID 的缓存, 减少重复生成 / 查询同一名称时的 JDBC 查询 (#198) */
  private final Cache<String, UUID> boundUuidCache =
      CacheBuilder.newBuilder()
          .maximumSize(10_000)
          .expireAfterAccess(Duration.ofMinutes(10))
          .build();

  private final String serverId;

  private volatile NamePool cachedPool;
  private volatile NamePoolKey cachedPoolKey;

  /** 名字池不可变配置快照, 配置重载后键变化会自动重建, 无需额外挂钩子。 */
  private record NamePoolKey(
      List<String> chineseCommon,
      List<String> chineseNormal,
      List<String> chineseRare,
      List<String> englishCommon,
      List<String> englishNormal,
      List<String> englishRare,
      int chineseRatio,
      double commonWeight,
      double normalWeight,
      double rareWeight) {}

  private static List<String> copyNames(@Nullable List<String> list) {
    return list == null ? List.of() : List.copyOf(list);
  }

  private NamePool namePool() {
    var key =
        new NamePoolKey(
            copyNames(config.getNamePoolChineseCommon()),
            copyNames(config.getNamePoolChineseNormal()),
            copyNames(config.getNamePoolChineseRare()),
            copyNames(config.getNamePoolEnglishCommon()),
            copyNames(config.getNamePoolEnglishNormal()),
            copyNames(config.getNamePoolEnglishRare()),
            config.getNamePoolChineseRatio(),
            config.getNamePoolCommonWeight(),
            config.getNamePoolNormalWeight(),
            config.getNamePoolRareWeight());
    var pool = this.cachedPool;
    if (pool != null && key.equals(this.cachedPoolKey)) {
      return pool;
    }
    pool = NamePool.fromConfig(config);
    this.cachedPool = pool;
    this.cachedPoolKey = key;
    return pool;
  }

  @Inject
  public NameManager(
      UsedIdRepository legacyUsedIdRepository,
      FakeplayerProfileRepository profileRepository,
      FakeplayerConfig config) {
    this.legacyUsedIdRepository = legacyUsedIdRepository;
    this.profileRepository = profileRepository;
    this.config = config;

    var file = new File(Main.getInstance().getDataFolder(), "serverid");
    serverId =
        Optional.ofNullable(loadServerId(file))
            .orElseGet(
                () -> {
                  var uuid = UUID.randomUUID().toString();
                  try (var out = new FileWriter(file, StandardCharsets.UTF_8)) {
                    IOUtils.write(uuid, out);
                  } catch (IOException e) {
                    throw new UncheckedIOException(e);
                  }
                  return uuid;
                });
  }

  private static @Nullable String loadServerId(@NotNull File file) {
    if (!file.exists()) {
      return null;
    }

    String serverId;
    try (var in = new FileReader(file, StandardCharsets.UTF_8)) {
      serverId = IOUtils.toString(in);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }

    return serverId.isBlank() ? null : serverId;
  }

  private @Nullable UUID findBoundUuid(@NotNull String name) {
    var cached = this.boundUuidCache.getIfPresent(name);
    if (cached != null) {
      return cached;
    }
    var uuid = this.profileRepository.selectUUIDByName(name);
    if (uuid != null) {
      this.boundUuidCache.put(name, uuid);
    }
    return uuid;
  }

  private void rememberBoundUuid(@NotNull String name, @NotNull UUID uuid) {
    this.boundUuidCache.put(name, uuid);
  }

  /**
   * 通过名称生成 UUID
   *
   * @param name 名称
   * @return UUID
   */
  private @NotNull UUID getUUIDFromName(@NotNull String name) {
    {
      var uuid = this.findBoundUuid(name);
      if (uuid != null) {
        return uuid;
      }
    }

    // 共享假人模式: 使用名称生成确定性 UUID, 使不同玩家共享同一个假人
    if (config.isShareFakeplayer()) {
      var uuid = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
      profileRepository.insert(name, uuid);
      this.rememberBoundUuid(name, uuid);
      return uuid;
    }

    // 老数据迁移
    {
      var base = serverId + ":" + name;
      var legacyUUID = UUID.nameUUIDFromBytes(base.getBytes(StandardCharsets.UTF_8));
      if (legacyUsedIdRepository.contains(legacyUUID)) {
        profileRepository.insert(name, legacyUUID);
        legacyUsedIdRepository.remove(legacyUUID);
        this.rememberBoundUuid(name, legacyUUID);
        return legacyUUID;
      }
    }

    // 新逻辑
    for (int i = 0; i < 10; i++) {
      var uuid = UUID.randomUUID();
      if (legacyUsedIdRepository.contains(uuid)
          || profileRepository.existsByUUID(uuid)
          || Bukkit.getOfflinePlayer(uuid).hasPlayedBefore()) {
        continue;
      }
      profileRepository.insert(name, uuid);
      this.rememberBoundUuid(name, uuid);
      return uuid;
    }

    throw new IllegalStateException(
        "Failed to generate uuid for fake player '%s' after 10 attempts".formatted(name));
  }

  /**
   * 判断 UUID 是否属于有玩家数据的真实玩家，而不是假人 UUID。
   *
   * @param uuid UUID
   * @return 是否为真实玩家 UUID
   */
  public boolean isRealPlayerUUID(@NotNull UUID uuid) {
    return Bukkit.getOfflinePlayer(uuid).hasPlayedBefore()
        && !legacyUsedIdRepository.contains(uuid)
        && !profileRepository.existsByUUID(uuid);
  }

  /**
   * 通过自定义名称获取序列名
   *
   * @param sender 创建者
   * @param name 自定义名称
   * @return 序列名
   */
  public @NotNull SequenceName getSpecifiedName(
      @NotNull CommandSender sender, @NotNull String name) {
    name = this.normalizeName(name);

    // 已绑定的名称直接复用原 UUID。
    // 不能走 Bukkit.getOfflinePlayer(name): 按名称查询未命中时服务端会往 usercache 写一条占位记录,
    // 假人登录后 usercache 里就同名出现两个 UUID (#169)
    var boundUuid = this.findBoundUuid(name);
    if (boundUuid != null) {
      return new SequenceName("custom", 0, boundUuid, name);
    }

    // 只查缓存, 不触发落盘的按名称查询。
    // 从未在服务器玩过的名字缓存里没有, 直接走假人分支 —— 与原行为一致 (hasPlayedBefore 为 false 本就不算真人)
    var cached = Platforms.skinCompat().findCached(name);
    if (cached != null && this.isRealPlayerUUID(cached.getUniqueId())) {
      if (!sender.hasPermission(Permission.spawnNameForceReal)) {
        throw new IllegalCustomNameException(
            translatable(
                    "fakeplayer.spawn.error.name.used",
                    text(name, GOLD),
                    text(cached.getUniqueId().toString(), GOLD))
                .color(RED));
      }

      // 有权限: 强行使用该真实玩家的 UUID, 从而读取其玩家数据(背包、末影箱、经验等)
      return new SequenceName("custom", 0, cached.getUniqueId(), name);
    }

    return new SequenceName("custom", 0, this.getUUIDFromName(name), name);
  }

  /**
   * 用指定 UUID 创建假人
   *
   * @param sender 创建者
   * @param name 自定义名称
   * @param uuid 指定的 UUID
   * @return 序列名
   */
  public @NotNull SequenceName getSpecifiedName(
      @NotNull CommandSender sender, @NotNull String name, @NotNull UUID uuid) {
    var normalized = this.normalizeName(name);

    if (Bukkit.getPlayer(uuid) != null) {
      throw new IllegalCustomNameException(
          translatable("fakeplayer.spawn.error.uuid.online", text(uuid.toString(), GOLD))
              .color(RED));
    }

    var boundName = this.findBoundUuid(normalized);
    if (boundName != null && !boundName.equals(uuid)) {
      throw new IllegalCustomNameException(
          translatable(
                  "fakeplayer.spawn.error.uuid.name-bound",
                  text(normalized, GOLD),
                  text(boundName.toString(), GRAY))
              .color(RED));
    }

    if (this.profileRepository.existsByUUID(uuid) && boundName == null) {
      throw new IllegalCustomNameException(
          translatable("fakeplayer.spawn.error.uuid.in-use", text(uuid.toString(), GOLD))
              .color(RED));
    }

    if (boundName == null) {
      this.profileRepository.insert(normalized, uuid);
      this.rememberBoundUuid(normalized, uuid);
    }

    return new SequenceName("custom", 0, uuid, normalized);
  }

  /**
   * 名称是否已经被某个假人绑定过 (包括已经下线的记录)。
   *
   * @param name 名称
   * @return 是否已绑定
   */
  public boolean isNameBound(@NotNull String name) {
    return this.findBoundUuid(this.applyDecoration(name)) != null;
  }

  /**
   * 解除名称绑定, 使该名称下次被使用时可以拿到新的 UUID。
   *
   * @param name 名称
   */
  public void releaseName(@NotNull String name) {
    this.profileRepository.deleteByName(name);
    this.profileRepository.deleteByName(this.applyDecoration(name));
    this.boundUuidCache.invalidate(name);
    this.boundUuidCache.invalidate(this.applyDecoration(name));
  }

  /**
   * 只校验并规范化名称, 不建立名称与 UUID 的绑定。
   *
   * <p>调用方需要在「动别人的数据之前」确认名称可用时用它: {@link #getSpecifiedName(CommandSender, String)} 会顺手写入绑定,
   * 校验失败与副作用就分不开。
   *
   * @param name 自定义名称 (不含前缀)
   * @return 加上前缀后的实际名称
   * @throws IllegalCustomNameException 名称不合法或与在线玩家冲突
   */
  public @NotNull String validateName(@NotNull String name) {
    return this.normalizeName(name);
  }

  /** 给名称加上前缀与后缀 */
  private @NotNull String applyDecoration(@NotNull String name) {
    if (StringUtils.isNotBlank(config.getNamePrefix())) {
      name = config.getNamePrefix().trim() + name;
    }
    if (StringUtils.isNotBlank(config.getNameSuffix())) {
      name = name + config.getNameSuffix().trim();
    }
    return name;
  }

  /** 校验并规范化自定义名称 (前缀、后缀、长度、字符集、在线冲突) */
  private @NotNull String normalizeName(@NotNull String name) {
    name = this.applyDecoration(name);
    if (name.startsWith("-")) {
      throw new IllegalCustomNameException(
          translatable("fakeplayer.spawn.error.name.start-with-illegal-character", text("-", WHITE))
              .color(RED));
    }

    if (name.length() > MAX_LENGTH) {
      throw new IllegalCustomNameException(
          translatable("fakeplayer.spawn.error.name.too-long", text(MAX_LENGTH, WHITE)).color(RED));
    }

    if (name.length() < MIN_LENGTH) {
      throw new IllegalCustomNameException(
          translatable("fakeplayer.spawn.error.name.too-short", text(MIN_LENGTH, WHITE))
              .color(RED));
    }

    if (!config.getNamePattern().asPredicate().test(name)) {
      throw new IllegalCustomNameException(
          translatable("fakeplayer.spawn.error.name.invalid", RED));
    }

    var player = Bukkit.getPlayerExact(name);
    if (player != null) {
      throw new IllegalCustomNameException(
          player.isDead()
              ? translatable(
                      "fakeplayer.spawn.error.name.online-dead",
                      text(name, GOLD),
                      text("/fp respawn", DARK_GREEN))
                  .color(RED)
              : translatable("fakeplayer.spawn.error.name.online", text(name, GOLD)).color(RED));
    }

    if (this.isPacketNameTaken(name)) {
      throw new IllegalCustomNameException(
          translatable("fakeplayer.spawn.error.name.online", text(name, GOLD)).color(RED));
    }

    return name;
  }

  /** 名称是否已被在线玩家占用, 包括仅数据包假人 (它们不在 Bukkit 在线玩家列表里) */
  private boolean isNameTaken(@NotNull String name) {
    return Bukkit.getPlayerExact(name) != null || this.isPacketNameTaken(name);
  }

  private boolean isPacketNameTaken(@NotNull String name) {
    var packetManager = Main.getInstance().getPacketFakeplayerManager();
    return packetManager != null && packetManager.isFake(name);
  }

  /**
   * 获取一个序列名
   *
   * @param creator 创建者
   * @return 序列名
   */
  public @NotNull SequenceName getRegularName(@NotNull CommandSender creator) {
    if (config.isNamePoolEnabled()) {
      var pooled = this.getNameFromPool();
      if (pooled != null) {
        return new SequenceName("pool", 0, this.getUUIDFromName(pooled), pooled);
      }
      log.warning("Name pool could not produce an available name, falling back to name-template");
    }

    var source = config.getNameTemplate();
    if (source.isBlank()) {
      source = creator.getName();
    }
    source = source.replace("%c", creator.getName());
    var decorated = this.applyDecoration(source);
    var suffix =
        StringUtils.isNotBlank(config.getNameSuffix()) ? config.getNameSuffix().trim() : "";
    // 后缀放在最后, 序号插在它前面 (Bot_1_bot)。截断时优先砍中间的名字部分, 保证前后缀不丢。
    var base =
        suffix.isEmpty() ? decorated : decorated.substring(0, decorated.length() - suffix.length());

    var ns =
        nameSources.computeIfAbsent(source, ignored -> new NameSource(config.getMaxSpawnLimit()));
    var popped = new int[10];
    var poppedCount = 0;
    try {
      for (int i = 0; i < 10; i++) {
        var seq = ns.pop();
        popped[poppedCount++] = seq;
        var seqSuffix = "_" + (seq + 1);
        var budget = MAX_LENGTH - seqSuffix.length() - suffix.length();
        if (budget <= 0) {
          break;
        }
        var nameBase = base.length() > budget ? base.substring(0, budget) : base;
        var name = nameBase + seqSuffix + suffix;

        if (this.isNameTaken(name)) {
          continue;
        }

        poppedCount--; // 该序号已随新名称占用, 不归还
        return new SequenceName(source, seq, this.getUUIDFromName(name), name);
      }
    } finally {
      // 未成功使用的序号必须归还 NameSource, 否则重名跳过或预算耗尽会永久跳号并撑大池容量
      for (int j = 0; j < poppedCount; j++) {
        ns.push(popped[j]);
      }
    }

    String name;
    for (int i = 0; i < 10; i++) {
      name = RandomStringUtils.randomAlphanumeric(MAX_LENGTH);
      if (this.isNameTaken(name)) {
        continue;
      }
      log.warning(
          "Failed to generate a regular name for fake player after 10 attempts, using a random name"
              + " as fallback: "
              + name);
      return new SequenceName("random", 0, this.getUUIDFromName(name), name);
    }

    throw new IllegalStateException(
        "Failed to generate a name for fake player based on creator '%s'"
            .formatted(creator.getName()));
  }

  private @Nullable String getNameFromPool() {
    var pool = namePool();
    var random = ThreadLocalRandom.current();
    var tried = new HashSet<String>();
    var maxAttempts = Math.min(64, Math.max(32, pool.size()));
    for (int i = 0; i < maxAttempts; i++) {
      var candidate = pool.next(random);
      if (candidate == null) {
        return null;
      }
      var name = this.applyDecoration(candidate);
      if (!tried.add(name)) {
        continue;
      }
      if (name.length() < MIN_LENGTH || name.length() > MAX_LENGTH) {
        continue;
      }
      if (name.startsWith("-")) {
        continue;
      }
      if (!config.getNamePattern().asPredicate().test(name)) {
        continue;
      }
      if (this.isNameTaken(name)) {
        continue;
      }
      return name;
    }
    return null;
  }

  /**
   * 归还序列名
   *
   * @param group 分组
   * @param sequence 序列
   */
  public void unregister(@NotNull String group, int sequence) {
    if (sequence < 0) {
      return;
    }
    Optional.ofNullable(nameSources.get(group)).ifPresent(ns -> ns.push(sequence));
  }

  /**
   * 归还序列名
   *
   * @param sn 序列名
   */
  public void unregister(@NotNull SequenceName sn) {
    // pool/custom/random 的 sequence=0 只是固定占位, 并非从 NameSource 弹出, 不能归还到同名模板池
    if (sn.sequence() == 0
        && (sn.group().equals("pool")
            || sn.group().equals("custom")
            || sn.group().equals("random"))) {
      return;
    }
    this.unregister(sn.group(), sn.sequence());
  }
}
