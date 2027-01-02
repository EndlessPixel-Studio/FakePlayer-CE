package io.github.hello09x.fakeplayer.core.config;

import static net.kyori.adventure.text.Component.translatable;

import com.google.common.annotations.Beta;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.endlesspixel.fakeplayer.core.autoschedule.AutoSchedulePlanner;
import io.github.endlesspixel.fakeplayer.core.autoschedule.AutoScheduleProfile;
import io.github.endlesspixel.fakeplayer.core.autoschedule.AutoScheduleScene;
import io.github.endlesspixel.fakeplayer.core.database.DatabaseType;
import io.github.hello09x.devtools.core.config.ConfigUtils;
import io.github.hello09x.devtools.core.config.PluginConfig;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.command.Permission;
import io.github.hello09x.fakeplayer.core.repository.model.Feature;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.io.File;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.ToString;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Getter
@ToString
@Singleton
public class FakeplayerConfig extends PluginConfig {

  private static final Logger log = Main.getInstance().getLogger();

  private static final String defaultNameChars = "^[a-zA-Z0-9_]+$";

  private static final DateTimeFormatter SCHEDULE_TIME_FORMATTER =
      DateTimeFormatter.ofPattern("H:mm");

  /** 每位玩家最多多少个假人 */
  private int playerLimit;

  /** 按权限覆盖的玩家上限: 配置名 -> 上限 */
  private Map<String, Integer> spawnLimits;

  /** 服务器最多多少个假人 */
  private int serverLimit;

  /** 命名模版 */
  private String nameTemplate;

  /** 假人名称前缀 */
  private String namePrefix;

  /** 假人名称后缀 */
  private String nameSuffix;

  /** 是否启用内置名字池 */
  private boolean namePoolEnabled;

  /** 名字池中中文拼音名字的百分比 (0-100) */
  private int namePoolChineseRatio;

  /** 名字池 common / normal / rare 三档的抽取权重 */
  private double namePoolCommonWeight;

  private double namePoolNormalWeight;
  private double namePoolRareWeight;

  /** 名字池中可按等级追加的自定义中英文名字 */
  private List<String> namePoolChineseCommon;

  private List<String> namePoolChineseNormal;
  private List<String> namePoolChineseRare;
  private List<String> namePoolEnglishCommon;
  private List<String> namePoolEnglishNormal;
  private List<String> namePoolEnglishRare;

  /** Incremented after each reload so derived config caches can invalidate cheaply. */
  private volatile long reloadGeneration;

  /** 名称样式, 颜色 */
  private NamedTextColor nameStyleColor;

  /** 名称样式, 格式 */
  private List<TextDecoration> nameStyleDecorations;

  /** 创建者玩家下线时是否跟随下线 */
  private boolean followQuiting;

  /**
   * 创建者玩家下线时是否<strong>立即</strong>清理其假人
   *
   * <p>默认的跟随下线是基于定时轮询, 开启后会在玩家退出时立刻就清理
   */
  private boolean followQuitingForce;

  /** 创建者玩家下线后延迟多少秒执行立即清理 */
  private int followQuitingForceDelay;

  /** 是否探测 IP */
  private boolean detectIp;

  /** 是否启用按最近一分钟平均 TPS 动态调整玩家上限 */
  private boolean tpsAdaptiveEnabled;

  /** TPS 检测间隔 (秒) */
  private int tpsAdaptiveInterval;

  /** 最近一分钟平均 TPS 低于该值时逐级降低上限 */
  private double tpsAdaptiveThreshold;

  /** 动态上限的最低值 */
  private int tpsAdaptiveMinCount;

  /** 是否启用时段 / 负载自动调度 */
  private boolean autoScheduleEnabled;

  /** 自动调度周期 (秒) */
  private int autoScheduleInterval;

  /** 每周期最多增减的假人数量, 0 表示不限制 */
  private int autoScheduleBatchSize;

  /** 未匹配到场景时使用的档位 */
  private String autoScheduleDefaultProfile;

  /** 默认场景设置: auto 或配置中的场景名 */
  private String autoScheduleScene;

  /** 自动调度档位定义 */
  private Map<String, AutoScheduleProfile> autoScheduleProfiles;

  /** 自动调度场景定义, 保持配置顺序 */
  private Map<String, AutoScheduleScene> autoScheduleScenes;

  /** 由当前配置构建的解析器 */
  private AutoSchedulePlanner autoSchedulePlanner;

  /** 每 tick 假人动作执行次数上限, 0 或负数表示不限制 */
  private int actionPerTickLimit;

  /** 每 tick 最多执行实体运算 (doTick) 的假人数, 0 表示不限制 */
  private int entityTickPerTickLimit;

  /** GOTO 卡住时是否允许传送靠近目标 */
  private boolean gotoUnstuckTeleport;

  /** GOTO 卡住时是否允许挖掉正前方阻挡方块 */
  private boolean gotoUnstuckDig;

  /** GOTO 目标附近没有落脚点时是否允许挖掘出落脚点 */
  private boolean gotoUnreachableDig;

  /** GOTO 是否启用实验性 A* 方块寻路 */
  private boolean gotoPathfindingEnabled;

  /** 单次 A* 寻路最多扩展的节点数 */
  private int gotoPathfindingMaxNodes;

  /** 单次 A* 寻路时间预算 (毫秒) */
  private int gotoPathfindingTimeBudgetMs;

  /** 超过此水平距离跳过 A* 寻路, 0 表示不限制 */
  private int gotoPathfindingMaxDistance;

  /** 是否通过 Vault 对假人创建者计费 */
  private boolean economyEnabled;

  /** OP 是否免除经济费用 */
  private boolean economyOpExempt;

  /** 生成一个假人的费用 */
  private double economySpawnCost;

  /** 假人每次发言的费用 */
  private double economySayCost;

  /** AI 聊天固定单价, 大于 0 时优先于按 token 计费 */
  private double economyAichatFlat;

  /** AI 聊天每 1000 prompt tokens 的费用 */
  private double economyAichatPromptPer1k;

  /** AI 聊天每 1000 completion tokens 的费用 */
  private double economyAichatCompletionPer1k;

  /** packet-only 假人的服务器总数上限 */
  private int packetOnlyMax;

  /** packet-only 假人在 Tab 中显示的延迟 */
  private int packetOnlyLatency;

  /** 创建前执行命令 */
  private List<String> preSpawnCommands;

  /** 创建时执行命令 */
  private List<String> postSpawnCommands;

  /** 创建后执行命令 */
  private List<String> afterSpawnCommands;

  /** 退出前执行命令 */
  private List<String> postQuitCommands;

  /** 退出后命令 */
  private List<String> afterQuitCommands;

  /** 自执行命令 */
  private List<String> selfCommands;

  /** 退出时是否丢弃背包物品 */
  private boolean dropInventoryOnQuiting;

  /** 是否保存假人存档 */
  private boolean persistData;

  /** 死亡时是否踢出游戏 */
  private boolean kickOnDead;

  /** 假人死亡时是否广播死亡消息 */
  private boolean deathMessage;

  /**
   * 假人是否像真实玩家一样达成并播报成就
   *
   * <p>关闭后假人不会授予任何进度, 也不会写入进度存档
   */
  private boolean advancements;

  /** 是否在服务器启动后自动恢复上次在线的假人 */
  private boolean restoreOnStart;

  /** 数据库类型, 改完需要重启 */
  private DatabaseType databaseType;

  /** SQLite 数据文件的 JDBC url, 迁移时即使当前用的是 mysql 也需要它 */
  private String sqliteUrl;

  private String databaseDriver;

  private String databaseUrl;

  private String databaseUsername;

  private String databasePassword;

  private int databaseMaxPoolSize;

  private long databaseConnectionTimeout;

  /**
   * 是否使用确定性 UUID (基于假人名称), 使不同玩家能共享同一个假人
   *
   * <p>开启后同一名称始终生成相同 UUID, 关闭则每次生成随机 UUID
   */
  private boolean shareFakeplayer;

  /** 自定义名称规则 */
  private Pattern namePattern;

  /** 检测更新 */
  private boolean checkForUpdates;

  /** 重复检测更新的间隔 (小时), 0 表示只在开服时检测一次 */
  private int updateCheckIntervalHours;

  /** 发现新版本时是否直接下载到 plugins/update, 由服务端核心在下次启动时替换 */
  private boolean updateDownload;

  /** 更新包下载超时 (秒) */
  private int updateDownloadTimeoutSeconds;

  /** 检查/下载更新时是否跳过证书校验 (内网镜像或代理的证书链不完整时用) */
  private boolean updateIgnoreSslErrors;

  /**
   * 假人在 Tab 列表里显示的延迟 (ping)
   *
   * <p>空表示不模拟; 1 个元素表示固定值, 2 个元素表示在 [最小值, 最大值] 之间随机
   */
  private List<Integer> customPing;

  /** 是否让延迟在设定值附近小幅波动, 避免看起来像写死的 */
  private boolean customPingDynamic;

  /** 延迟波动任务的执行间隔 (tick) */
  private int customPingDynamicInterval;

  /** 每次延迟波动的最大步长 */
  private int customPingDynamicStep;

  /** 延迟波动时是否立即广播给客户端 */
  private boolean customPingDynamicBroadcast;

  /** 是否按 LuckPerms 分组排列假人的 TAB 条目 */
  private boolean tabSortEnabled;

  /** 无法从 LuckPerms 读取分组时使用的默认组 */
  private String tabSortDefaultGroup;

  /** 是否把 LuckPerms 组前缀 / 后缀显示在 TAB 中 */
  private boolean tabSortShowGroupPrefix;

  /** 默认假人存活时间 */
  @Nullable private Duration lifespan;

  /** 开发者调试模式 */
  private boolean debug;

  /** 防止踢出 */
  private PreventKicking preventKicking;

  /** 按踢出原因关键字忽略 (小写, 已去除空白项) */
  private List<String> preventKickingIgnoreReasons = List.of();

  /** invsee 实现方式 */
  private InvseeImplement invseeImplement;

  /** 允许非 OP 玩家打开假人背包 */
  private boolean allowNonOpOpenInv;

  /** 真实皮肤 */
  @Beta private boolean defaultOnlineSkin;

  private Map<Feature, String> defaultFeatures;

  /**
   * 自动补货时工具磨损到多少百分比自动修复
   *
   * <p>取值 0-100, 0 表示不自动修复工具
   */
  private int replenishToolsDurabilityThreshold;

  /** 主手工具剩余耐久低于该值时尝试从背包替换 */
  private int toolReplacementRemainingDurabilityThreshold;

  /** 假人生成后是否自动登录 */
  private boolean autoLogin;

  /** 自动注册命令模板, %password% 会被替换为数据库中存储的密码 */
  private String registerCommand;

  /** 自动登录命令模板, %password% 会被替换为数据库中存储的密码 */
  private String loginCommand;

  /** 随机密码字符集, 为空表示不自动生成密码 */
  private String randomPasswordCharset;

  /** 随机密码长度 */
  private int randomPasswordLength;

  /** 修改密码命令模板, %oldpassword% 与 %newpassword% 分别替换为旧密码和新密码 */
  private String changePasswordCommand;

  /**
   * 是否忽略版本检查强制在不支持的 Minecraft 版本上运行
   *
   * <p>开启后会以第一个可用的 NMSBridge 实现兜底, 可能因 NMS 不兼容而崩溃, 风险自负
   */
  private boolean forcedExecution;

  /** 是否启用跨代理假人数量同步 */
  private boolean proxySyncEnabled;

  /** 代理同步上报周期 (秒) */
  private int proxySyncInterval;

  /** 是否允许代理端批量管理命令在本服执行 */
  private boolean proxySyncBatchCommands;

  /** 与代理端共用的批量管理签名密钥 */
  private String proxySyncSecret;

  /** 是否启用 HTTP 远程管理接口 */
  private boolean httpAdminEnabled;

  /** HTTP 服务监听地址 */
  private String httpAdminHost;

  /** HTTP 服务监听端口 */
  private int httpAdminPort;

  /** HTTP 接口鉴权令牌, 为空时启动时随机生成 */
  private String httpAdminToken;

  /** HTTP 接口的具名 API Key 列表, 每个 Key 只能访问 endpoints 内的接口 */
  private List<HttpApiKey> httpAdminKeys = List.of();

  /** 是否启用 list 接口 */
  private boolean httpAdminList;

  /** 是否启用 sysinfo 接口 */
  private boolean httpAdminSysinfo;

  /** 是否启用 spawn 接口 */
  private boolean httpAdminSpawn;

  /** 是否启用 kick 接口 */
  private boolean httpAdminKick;

  /** 是否启用 kill 接口 */
  private boolean httpAdminKill;

  /** 是否启用 say 接口 */
  private boolean httpAdminSay;

  /** 是否启用 HTTP 接口 /aichat */
  private boolean httpAdminAichat;

  /** 是否启用 status 接口 */
  private boolean httpAdminStatus;

  /** 是否启用 info 接口 */
  private boolean httpAdminInfo;

  /** 是否启用 action 接口 */
  private boolean httpAdminAction;

  /** 是否启用 stop 接口 */
  private boolean httpAdminStop;

  /** 是否启用 teleport 接口 */
  private boolean httpAdminTeleport;

  /** 是否启用 look 接口 */
  private boolean httpAdminLook;

  /** 是否启用 hold 接口 */
  private boolean httpAdminHold;

  /** 是否启用 swap 接口 */
  private boolean httpAdminSwap;

  /** 是否启用 respawn 接口 */
  private boolean httpAdminRespawn;

  /** 是否启用 cmd 接口 */
  private boolean httpAdminCmd;

  /** 是否启用批量接口 (kickall / killall / sayall) */
  private boolean httpAdminBatch;

  /** 是否启用 goto 接口 */
  private boolean httpAdminGoto;

  /** 是否启用 setping 接口 */
  private boolean httpAdminSetPing;

  /** 是否启用 sneak 接口 */
  private boolean httpAdminSneak;

  /** 是否启用 sprint 接口 */
  private boolean httpAdminSprint;

  /** 是否启用 reload 接口 */
  private boolean httpAdminReload;

  /** 是否启用 script 接口 (/script/list, /script/run) */
  private boolean httpAdminScript;

  /** 是否允许 GET 请求。关闭后仅接受 POST */
  private boolean httpAdminAllowGet;

  /** Host / Origin 白名单, 为空时不校验。用于缓解 DNS rebinding */
  private List<String> httpAdminAllowedHosts;

  /** 禁止通过 HTTP API 查询或操作的假人名称 (小写, 大小写不敏感) */
  private Set<String> httpAdminBlockedPlayers = Set.of();

  /** 是否启用跨域请求 (CORS) */
  private boolean httpAdminCorsEnabled;

  /** CORS 允许的来源, {@code *} 表示任意来源 */
  private List<String> httpAdminCorsOrigins;

  /** CORS 预检结果的缓存秒数 */
  private int httpAdminCorsMaxAge;

  /** 每个来源 IP 每分钟允许的请求数 */
  private int httpAdminRequestsPerMinute;

  /** 连续鉴权失败多少次后锁定来源 IP, 0 表示不锁定 */
  private int httpAdminAuthFailures;

  /** 鉴权失败锁定时长 (秒) */
  private int httpAdminLockoutSeconds;

  /** 是否启用 GET /events Server-Sent Events 事件流 */
  private boolean httpAdminEventsEnabled;

  /** SSE 心跳间隔 (秒) */
  private int httpAdminEventsHeartbeatSeconds;

  /** SSE 同时连接上限 */
  private int httpAdminEventsMaxConnections;

  /** 每个 API Key 的 SSE 同时连接上限 */
  private int httpAdminEventsMaxConnectionsPerKey;

  /** 每个 SSE 连接的待发送事件队列上限 */
  private int httpAdminEventsQueueSize;

  /** TPS 低阈值告警阈值; <= 0 表示关闭 */
  private double httpAdminEventsTpsThreshold;

  /** 两次 TPS 告警的最小间隔 (秒) */
  private int httpAdminEventsTpsCooldownSeconds;

  /** 是否开放 GET /metrics (默认关闭) */
  private boolean httpAdminMetrics;

  /** 审计日志是否启用 */
  private boolean auditEnabled;

  /** 审计日志保留天数 */
  private int auditRetentionDays;

  /** 是否在审计日志中记录命令原文 */
  private boolean auditLogCommands;

  /** 单个审计日志文件最大大小 (MB) */
  private int auditMaxFileSizeMb;

  /** AuthMe 6 同名重复登录修复 */
  private boolean authmeGhostFix;

  /** AuthMe 6 Floodgate 基岩自动登录 */
  private boolean authmeFloodgateAutoLogin;

  /** AuthMe 6 PAPI 占位符补充 */
  private boolean authmePlaceholderApi;

  /** 自动进食的饱食度阈值; <= 0 关闭 */
  private int autoEatHungerThreshold;

  /** 自动进食的生命值阈值; <= 0 关闭 */
  private int autoEatHealthThreshold;

  /** 自动进食检查间隔 (tick) */
  private int autoEatIntervalTicks;

  /** 自动进食是否过滤有负面效果的食物 */
  private boolean autoEatAvoidHarmfulFood;

  /** 自动钓鱼是否补竿 */
  private boolean autofishRestockRod;

  /** 自动钓鱼是否把鱼获存进附近容器 */
  private boolean autofishStoreCatch;

  /** 自动钓鱼触发存鱼获的背包空格阈值 */
  private int autofishFullInventoryThreshold;

  @Inject
  public FakeplayerConfig() {
    super(Main.getInstance());
  }

  /** 实际可用的上限: 命中的权限节点取最大值, 没有则沿用 player-limit */
  public int getSpawnLimit(@NotNull CommandSender sender) {
    var limit = this.playerLimit;
    if (!(sender instanceof Player player)) {
      return limit;
    }
    for (var entry : this.spawnLimits.entrySet()) {
      if (player.hasPermission(Permission.spawnLimit + "." + entry.getKey())) {
        limit = Math.max(limit, entry.getValue());
      }
    }
    return limit;
  }

  /** 配置里出现过的最大上限, 用于名称序号池与 TPS 扣减范围 */
  public int getMaxSpawnLimit() {
    var limit = this.playerLimit;
    for (var value : this.spawnLimits.values()) {
      limit = Math.max(limit, value);
    }
    return limit;
  }

  private static int maxIfZero(int value) {
    return value <= 0 ? Integer.MAX_VALUE : value;
  }

  /** 解析 database 段; 数据源在插件启用时构造, 因此改完需要重启才生效 */
  private void reloadDatabase(@NotNull FileConfiguration file) {
    var dataFolder = Main.getInstance().getDataFolder();
    // 老版本的数据文件就叫 data.db, 换名字等于让用户丢数据
    this.sqliteUrl = "jdbc:sqlite:" + new File(dataFolder, "data.db").getAbsolutePath();
    this.databaseType = DatabaseType.parse(file.getString("database.type", "sqlite"));

    if (this.databaseType.isMysql()) {
      var host = file.getString("database.mysql.host", "127.0.0.1");
      var port = file.getInt("database.mysql.port", 3306);
      var database = file.getString("database.mysql.database", "fakeplayer");
      var parameters =
          file.getString("database.mysql.parameters", "useSSL=false&characterEncoding=utf8");
      this.databaseDriver = "com.mysql.cj.jdbc.Driver";
      this.databaseUrl =
          "jdbc:mysql://%s:%d/%s".formatted(host, port, database)
              + (parameters == null || parameters.isBlank() ? "" : "?" + parameters);
      this.databaseUsername = file.getString("database.mysql.username", "root");
      this.databasePassword = file.getString("database.mysql.password", "");
      this.databaseMaxPoolSize = Math.max(1, file.getInt("database.mysql.max-pool-size", 6));
      this.databaseConnectionTimeout =
          Math.max(1000L, file.getLong("database.mysql.connection-timeout", 5000L));
      return;
    }

    this.databaseDriver = "org.sqlite.JDBC";
    this.databaseUrl = this.sqliteUrl;
    this.databaseUsername = null;
    this.databasePassword = null;
    // SQLite 只允许一个写连接, 池开大只会互相抢锁
    this.databaseMaxPoolSize = 1;
    this.databaseConnectionTimeout = 5000L;
  }

  @Override
  protected void reload(@NotNull FileConfiguration file) {
    this.playerLimit = maxIfZero(file.getInt("player-limit", 1));
    this.spawnLimits = new LinkedHashMap<>();
    var spawnLimitSection = file.getConfigurationSection("spawn-limit");
    if (spawnLimitSection != null) {
      for (var node : spawnLimitSection.getKeys(false)) {
        var limit = spawnLimitSection.getInt(node, 0);
        if (limit > 0 && node.matches("[A-Za-z0-9_-]+")) {
          this.spawnLimits.put(node, limit);
        }
      }
    }
    this.serverLimit = maxIfZero(file.getInt("server-limit", 1000));
    this.followQuiting = file.getBoolean("follow-quiting", true);
    this.followQuitingForce = file.getBoolean("follow-quiting-force", false);
    this.followQuitingForceDelay = file.getInt("follow-quiting-force-delay", 3);
    this.detectIp = file.getBoolean("detect-ip", false);
    // 旧配置只有 kale-tps: 非 0 时等价于启用动态上限, 其数值作为阈值
    var legacyTps = file.getDouble("kale-tps", 0);
    this.tpsAdaptiveEnabled = file.getBoolean("tps-adaptive.enabled", legacyTps > 0);
    this.tpsAdaptiveInterval = Math.max(1, file.getInt("tps-adaptive.interval", 60));
    this.tpsAdaptiveThreshold =
        file.getDouble("tps-adaptive.threshold", legacyTps > 0 ? legacyTps : 17.0D);
    this.tpsAdaptiveMinCount = Math.max(0, file.getInt("tps-adaptive.min-count", 1));
    this.autoScheduleEnabled = file.getBoolean("auto-schedule.enabled", false);
    this.autoScheduleInterval = Math.max(1, file.getInt("auto-schedule.interval", 30));
    this.autoScheduleBatchSize = Math.max(0, file.getInt("auto-schedule.batch-size", 2));
    this.autoScheduleDefaultProfile =
        AutoSchedulePlanner.normalize(file.getString("auto-schedule.default-profile", "balanced"));
    if (this.autoScheduleDefaultProfile.isEmpty()) {
      this.autoScheduleDefaultProfile = "balanced";
    }
    this.autoScheduleScene =
        AutoSchedulePlanner.normalize(file.getString("auto-schedule.scene", "auto"));
    if (this.autoScheduleScene.isEmpty()) {
      this.autoScheduleScene = AutoSchedulePlanner.AUTO;
    }
    this.autoScheduleProfiles = parseAutoScheduleProfiles(file);
    this.autoScheduleScenes =
        parseAutoScheduleScenes(file, this.autoScheduleProfiles, this.autoScheduleDefaultProfile);
    this.autoSchedulePlanner =
        new AutoSchedulePlanner(
            this.autoScheduleProfiles, this.autoScheduleScenes, this.autoScheduleDefaultProfile);
    if (this.autoScheduleEnabled && this.autoScheduleProfiles.isEmpty()) {
      log.warning("auto-schedule is enabled but no profiles are configured");
    }
    if (this.autoScheduleEnabled
        && !this.autoScheduleScene.equals(AutoSchedulePlanner.AUTO)
        && !this.autoScheduleScenes.containsKey(this.autoScheduleScene)) {
      log.warning(
          "auto-schedule.scene refers to unknown scene '"
              + this.autoScheduleScene
              + "', falling back to the default profile");
    }
    this.actionPerTickLimit = maxIfZero(file.getInt("action-per-tick-limit", 200));
    this.entityTickPerTickLimit = Math.max(0, file.getInt("entity-tick-per-tick-limit", 0));
    this.gotoUnstuckTeleport = file.getBoolean("goto.unstuck.teleport", true);
    this.gotoUnstuckDig = file.getBoolean("goto.unstuck.dig", false);
    this.gotoUnreachableDig = file.getBoolean("goto.unreachable.dig", false);
    this.gotoPathfindingEnabled = file.getBoolean("goto.pathfinding.enabled", false);
    this.gotoPathfindingMaxNodes = Math.max(100, file.getInt("goto.pathfinding.max-nodes", 3000));
    this.gotoPathfindingTimeBudgetMs =
        Math.max(1, file.getInt("goto.pathfinding.time-budget-ms", 4));
    this.gotoPathfindingMaxDistance = Math.max(0, file.getInt("goto.pathfinding.max-distance", 64));
    this.economyEnabled = file.getBoolean("economy.enabled", false);
    this.economyOpExempt = file.getBoolean("economy.op-exempt", true);
    this.economySpawnCost = Math.max(0, file.getDouble("economy.cost.spawn", 0));
    this.economySayCost = Math.max(0, file.getDouble("economy.cost.say", 0));
    this.economyAichatFlat = Math.max(0, file.getDouble("economy.cost.aichat.flat", 0));
    this.economyAichatPromptPer1k =
        Math.max(0, file.getDouble("economy.cost.aichat.prompt-per-1k", 0));
    this.economyAichatCompletionPer1k =
        Math.max(0, file.getDouble("economy.cost.aichat.completion-per-1k", 0));
    this.packetOnlyMax = Math.max(0, file.getInt("packet-only.max", 100));
    this.packetOnlyLatency = Math.max(0, Math.min(1000, file.getInt("packet-only.latency", 20)));
    this.selfCommands = file.getStringList("self-commands");
    this.preSpawnCommands = file.getStringList("pre-spawn-commands");
    this.postSpawnCommands = file.getStringList("post-spawn-commands");
    this.afterSpawnCommands = file.getStringList("after-spawn-commands");
    this.postQuitCommands = file.getStringList("post-quit-commands");
    this.afterQuitCommands = file.getStringList("after-quit-commands");
    this.nameTemplate = file.getString("name-template", "");
    this.dropInventoryOnQuiting = file.getBoolean("drop-inventory-on-quiting", true);
    this.persistData = file.getBoolean("persist-data", true);
    this.kickOnDead = file.getBoolean("kick-on-dead", true);
    this.deathMessage = file.getBoolean("death-message", false);
    this.restoreOnStart = file.getBoolean("restore-on-start", false);
    this.reloadDatabase(file);
    this.advancements = file.getBoolean("advancements", true);
    this.shareFakeplayer = file.getBoolean("share-fakeplayer", false);
    this.checkForUpdates = file.getBoolean("check-for-updates", true);
    this.updateCheckIntervalHours = Math.max(0, file.getInt("update-check-interval-hours", 24));
    this.updateDownload = file.getBoolean("update-download", false);
    this.updateDownloadTimeoutSeconds =
        Math.max(5, file.getInt("update-download-timeout-seconds", 60));
    this.updateIgnoreSslErrors = file.getBoolean("update-ignore-ssl-errors", false);
    this.namePattern = getNamePattern(file);
    this.preventKicking = this.getPreventKicking(file);
    this.preventKickingIgnoreReasons = this.getPreventKickingIgnoreReasons(file);
    this.nameTemplate = getNameTemplate(file);
    this.namePrefix = file.getString("name-prefix", "");
    this.nameSuffix = file.getString("name-suffix", "");
    this.namePoolEnabled = file.getBoolean("name-pool.enabled", false);
    this.namePoolChineseRatio =
        Math.max(0, Math.min(100, file.getInt("name-pool.chinese-ratio", 50)));
    this.namePoolCommonWeight = Math.max(0, file.getDouble("name-pool.weights.common", 3));
    this.namePoolNormalWeight = Math.max(0, file.getDouble("name-pool.weights.normal", 2));
    this.namePoolRareWeight = Math.max(0, file.getDouble("name-pool.weights.rare", 1));
    this.namePoolChineseCommon = nonBlankList(file, "name-pool.chinese.common");
    this.namePoolChineseNormal = nonBlankList(file, "name-pool.chinese.normal");
    this.namePoolChineseRare = nonBlankList(file, "name-pool.chinese.rare");
    this.namePoolEnglishCommon = nonBlankList(file, "name-pool.english.common");
    this.namePoolEnglishNormal = nonBlankList(file, "name-pool.english.normal");
    this.namePoolEnglishRare = nonBlankList(file, "name-pool.english.rare");
    if (this.namePoolEnabled
        && this.namePoolCommonWeight + this.namePoolNormalWeight + this.namePoolRareWeight <= 0) {
      log.warning("name-pool is enabled but all tier weights are 0; the name pool will be skipped");
    }
    this.lifespan = getLifespan(file);

    this.defaultOnlineSkin = file.getBoolean("default-online-skin", false);
    this.defaultFeatures =
        Arrays.stream(Feature.values())
            .collect(
                Collectors.toMap(
                    Function.identity(),
                    key ->
                        file.getString("default-features." + key.name(), key.getDefaultOption())));
    this.invseeImplement =
        ConfigUtils.getEnum(file, "invsee-implement", InvseeImplement.class, InvseeImplement.AUTO);
    this.allowNonOpOpenInv = file.getBoolean("allow-non-op-open-inv", false);
    this.debug = file.getBoolean("debug", false);
    this.replenishToolsDurabilityThreshold = file.getInt("replenish.tools.durability-threshold", 0);
    this.toolReplacementRemainingDurabilityThreshold =
        Math.max(0, file.getInt("tool-replacement.remaining-durability-threshold", 10));
    // 新版树形键优先; 兼容旧版平铺键 (auto-login / register / login / random-password*)
    this.autoLogin =
        file.getBoolean(
            "auto-login.command.enabled",
            file.isBoolean("auto-login") && file.getBoolean("auto-login"));
    this.registerCommand =
        file.getString(
            "auto-login.command.register",
            file.getString("register", "/reg %password% %password%"));
    this.loginCommand =
        file.getString("auto-login.command.login", file.getString("login", "/login %password%"));
    this.randomPasswordCharset =
        file.getString("auto-login.random-password.charset", file.getString("random-password", ""));
    var randomLength =
        file.getInt("auto-login.random-password.length", file.getInt("random-password-length", 12));
    this.randomPasswordLength = randomLength <= 0 ? 12 : randomLength;
    this.changePasswordCommand =
        file.getString(
            "auto-login.command.change-password",
            file.getString(
                "change-password", "/changepassword %oldpassword% %newpassword% %newpassword%"));
    this.forcedExecution = file.getBoolean("forced-execution", false);

    this.httpAdminEnabled = file.getBoolean("http-admin.enabled", false);
    this.httpAdminHost = file.getString("http-admin.host", "0.0.0.0");
    this.httpAdminPort = file.getInt("http-admin.port", 3253);
    this.proxySyncEnabled = file.getBoolean("proxy-sync.enabled", false);
    this.proxySyncInterval = Math.max(1, file.getInt("proxy-sync.interval", 5));
    this.proxySyncBatchCommands = file.getBoolean("proxy-sync.batch-commands", false);
    this.proxySyncSecret = file.getString("proxy-sync.secret", "").trim();

    this.httpAdminToken = file.getString("http-admin.token", "");
    this.httpAdminKeys = parseHttpAdminKeys(file.getMapList("http-admin.keys"));
    // 各接口的开关: 统一走 interfaceEnabled, 避免 22 次重复的长键名前缀
    this.httpAdminList = interfaceEnabled(file, "list");
    this.httpAdminSysinfo = interfaceEnabled(file, "sysinfo");
    this.httpAdminSpawn = interfaceEnabled(file, "spawn");
    this.httpAdminKick = interfaceEnabled(file, "kick");
    this.httpAdminKill = interfaceEnabled(file, "kill");
    this.httpAdminSay = interfaceEnabled(file, "say");
    this.httpAdminAichat = interfaceEnabled(file, "aichat");
    this.httpAdminStatus = interfaceEnabled(file, "status");
    this.httpAdminInfo = interfaceEnabled(file, "info");
    this.httpAdminAction = interfaceEnabled(file, "action");
    this.httpAdminStop = interfaceEnabled(file, "stop");
    this.httpAdminTeleport = interfaceEnabled(file, "teleport");
    this.httpAdminLook = interfaceEnabled(file, "look");
    this.httpAdminHold = interfaceEnabled(file, "hold");
    this.httpAdminSwap = interfaceEnabled(file, "swap");
    this.httpAdminRespawn = interfaceEnabled(file, "respawn");
    this.httpAdminCmd = interfaceEnabled(file, "cmd");
    this.httpAdminBatch = interfaceEnabled(file, "batch");
    this.httpAdminGoto = interfaceEnabled(file, "goto");
    this.httpAdminSetPing = interfaceEnabled(file, "setping");
    this.httpAdminSneak = interfaceEnabled(file, "sneak");
    this.httpAdminSprint = interfaceEnabled(file, "sprint");
    this.httpAdminReload = interfaceEnabled(file, "reload");
    this.httpAdminScript = interfaceEnabled(file, "script");
    this.httpAdminMetrics = file.getBoolean("http-admin.interface.metrics", false);
    this.httpAdminAllowGet = file.getBoolean("http-admin.allow-get", true);
    this.httpAdminAllowedHosts = nonBlankList(file, "http-admin.allowed-hosts");
    this.httpAdminBlockedPlayers =
        nonBlankList(file, "http-admin.blocked-players").stream()
            .map(value -> value.trim().toLowerCase(Locale.ROOT))
            .collect(Collectors.toUnmodifiableSet());
    this.httpAdminCorsEnabled = file.getBoolean("http-admin.cors.enabled", false);
    this.httpAdminCorsOrigins = nonBlankList(file, "http-admin.cors.allowed-origins");
    this.httpAdminCorsMaxAge = Math.max(0, file.getInt("http-admin.cors.max-age", 600));
    this.httpAdminRequestsPerMinute =
        Math.max(1, file.getInt("http-admin.rate-limit.requests-per-minute", 120));
    this.httpAdminAuthFailures =
        Math.max(0, file.getInt("http-admin.rate-limit.auth-failures", 10));
    this.httpAdminLockoutSeconds =
        Math.max(1, file.getInt("http-admin.rate-limit.lockout-seconds", 60));
    // 兼容 http-admin.events: false 的旧简写, 同时支持嵌套的 events.enabled
    var eventsRaw = file.get("http-admin.events");
    this.httpAdminEventsEnabled =
        eventsRaw instanceof Boolean bool
            ? bool
            : file.getBoolean("http-admin.events.enabled", false);
    this.httpAdminEventsHeartbeatSeconds =
        Math.max(1, Math.min(25, file.getInt("http-admin.events.heartbeat-seconds", 15)));
    this.httpAdminEventsMaxConnections =
        Math.max(1, Math.min(64, file.getInt("http-admin.events.max-connections", 16)));
    this.httpAdminEventsMaxConnectionsPerKey =
        Math.max(1, file.getInt("http-admin.events.max-connections-per-key", 4));
    this.httpAdminEventsQueueSize = Math.max(1, file.getInt("http-admin.events.queue-size", 256));
    var eventsTpsThreshold = file.getDouble("http-admin.events.tps-threshold", 16.0);
    this.httpAdminEventsTpsThreshold =
        Double.isFinite(eventsTpsThreshold) && eventsTpsThreshold >= 0 ? eventsTpsThreshold : 16.0;
    this.httpAdminEventsTpsCooldownSeconds =
        Math.max(0, file.getInt("http-admin.events.tps-cooldown-seconds", 30));
    this.auditEnabled = file.getBoolean("audit.enabled", false);
    this.auditRetentionDays = Math.max(0, file.getInt("audit.retention-days", 30));
    this.auditLogCommands = file.getBoolean("audit.log-commands", false);
    this.auditMaxFileSizeMb = Math.max(1, file.getInt("audit.max-file-size-mb", 16));
    this.customPing = parseCustomPing(file.getString("custom-ping"));
    this.customPingDynamic = file.getBoolean("custom-ping-dynamic", false);
    this.customPingDynamicInterval = Math.max(20, file.getInt("custom-ping-dynamic-interval", 200));
    this.customPingDynamicStep = Math.max(1, file.getInt("custom-ping-dynamic-step", 2));
    this.customPingDynamicBroadcast = file.getBoolean("custom-ping-dynamic-broadcast", true);
    this.tabSortEnabled = file.getBoolean("tab-sort.enabled", false);
    this.tabSortDefaultGroup = file.getString("tab-sort.default-group", "default");
    this.tabSortShowGroupPrefix = file.getBoolean("tab-sort.show-group-prefix", true);
    var nameStyles = nameStyles(file);
    this.nameStyleColor = this.getNameStyleColor(nameStyles);
    this.nameStyleDecorations = this.getNameStyleDecorations(nameStyles);

    this.authmeGhostFix = file.getBoolean("authme-compat.ghost-player-fix", true);
    this.authmeFloodgateAutoLogin = file.getBoolean("authme-compat.floodgate-auto-login", false);
    this.authmePlaceholderApi = file.getBoolean("authme-compat.placeholder-api", false);
    this.autoEatHungerThreshold = file.getInt("auto-eat.hunger-threshold", 14);
    this.autoEatHealthThreshold = file.getInt("auto-eat.health-threshold", 0);
    this.autoEatIntervalTicks = Math.max(1, file.getInt("auto-eat.interval-ticks", 20));
    this.autoEatAvoidHarmfulFood = file.getBoolean("auto-eat.avoid-harmful-food", true);
    this.autofishRestockRod = file.getBoolean("autofish.restock-rod", true);
    this.autofishStoreCatch = file.getBoolean("autofish.store-catch", true);
    this.autofishFullInventoryThreshold =
        Math.max(0, file.getInt("autofish.full-inventory-threshold", 2));

    if (this.isConfigFileOutOfDate()) {
      Schedulers.globalLater(
          Main.getInstance(),
          1,
          () -> {
            if (Main.getInstance().isEnabled()) {
              Main.getInstance()
                  .getComponentLogger()
                  .warn(translatable("fakeplayer.configuration.out-of-date"));
            }
          });
    }

    var preparingCommands = file.getStringList("preparing-commands");
    if (!preparingCommands.isEmpty()) {
      log.warning("preparing-commands is deprecated, use post-spawn-commands instead.");
      this.postSpawnCommands.addAll(preparingCommands);
    }

    var destroyCommands = file.getStringList("destroy-commands");
    if (!destroyCommands.isEmpty()) {
      log.warning("destroy-commands is deprecated, use post-quit-commands instead.");
      this.postQuitCommands.addAll(destroyCommands);
    }
    this.reloadGeneration++;
  }

  /**
   * 解析 {@code custom-ping} 配置
   *
   * @param raw 形如 {@code 30} 或 {@code 20,50} 的字符串; 留空或负数表示不模拟
   * @return 1 个元素表示固定值, 2 个元素表示 [最小值, 最大值]; 不模拟时为空列表
   */
  private static @NotNull List<Integer> parseCustomPing(@Nullable String raw) {
    if (raw == null || raw.isBlank()) {
      return List.of();
    }

    var values = new ArrayList<Integer>(2);
    for (var part : raw.split(",")) {
      try {
        values.add(Integer.parseInt(part.trim()));
      } catch (NumberFormatException ignored) {
        return List.of();
      }
    }

    if (values.isEmpty() || values.stream().anyMatch(value -> value < 0)) {
      return List.of();
    }
    if (values.size() == 1) {
      return List.of(values.get(0));
    }

    return List.of(Math.min(values.get(0), values.get(1)), Math.max(values.get(0), values.get(1)));
  }

  private static @NotNull Map<String, AutoScheduleProfile> parseAutoScheduleProfiles(
      @NotNull FileConfiguration file) {
    var section = file.getConfigurationSection("auto-schedule.profiles");
    if (section == null) {
      return defaultAutoScheduleProfiles();
    }
    var result = new LinkedHashMap<String, AutoScheduleProfile>();
    for (var rawKey : section.getKeys(false)) {
      var key = AutoSchedulePlanner.normalize(rawKey);
      if (!key.matches("[a-z0-9_-]+")) {
        log.warning("Ignoring auto-schedule profile with invalid name: " + rawKey);
        continue;
      }
      var sub = section.getConfigurationSection(rawKey);
      if (sub == null) {
        log.warning("Ignoring auto-schedule profile '" + rawKey + "': expected a section");
        continue;
      }
      result.put(
          key,
          new AutoScheduleProfile(
              key,
              Math.max(0, sub.getInt("count", 0)),
              Math.max(0D, sub.getDouble("per-player", 0D)),
              Math.max(0, sub.getInt("max", 0))));
    }
    return Map.copyOf(result);
  }

  private static @NotNull Map<String, AutoScheduleProfile> defaultAutoScheduleProfiles() {
    var profiles = new LinkedHashMap<String, AutoScheduleProfile>();
    profiles.put("lowcost", new AutoScheduleProfile("lowcost", 2, 0D, 10));
    profiles.put("balanced", new AutoScheduleProfile("balanced", 5, 1D, 30));
    profiles.put("pro", new AutoScheduleProfile("pro", 10, 2D, 60));
    return Collections.unmodifiableMap(profiles);
  }

  private static @NotNull Map<String, AutoScheduleScene> parseAutoScheduleScenes(
      @NotNull FileConfiguration file,
      @NotNull Map<String, AutoScheduleProfile> profiles,
      @NotNull String defaultProfile) {
    var section = file.getConfigurationSection("auto-schedule.scenes");
    if (section == null) {
      return Map.of();
    }
    var result = new LinkedHashMap<String, AutoScheduleScene>();
    for (var rawKey : section.getKeys(false)) {
      var key = AutoSchedulePlanner.normalize(rawKey);
      if (!key.matches("[a-z0-9_-]+")) {
        log.warning("Ignoring auto-schedule scene with invalid name: " + rawKey);
        continue;
      }
      var sub = section.getConfigurationSection(rawKey);
      if (sub == null) {
        log.warning("Ignoring auto-schedule scene '" + rawKey + "': expected a section");
        continue;
      }
      var profile = AutoSchedulePlanner.normalize(sub.getString("profile", defaultProfile));
      if (!profiles.containsKey(profile)) {
        log.warning(
            "Ignoring auto-schedule scene '" + rawKey + "': unknown profile '" + profile + "'");
        continue;
      }

      LocalTime start = null;
      LocalTime end = null;
      var rawTime = sub.getString("time", null);
      if (rawTime != null && !rawTime.isBlank()) {
        var parts = rawTime.trim().split("\\s*-\\s*", -1);
        if (parts.length != 2) {
          log.warning(
              "Ignoring auto-schedule scene '" + rawKey + "': invalid time range " + rawTime);
          continue;
        }
        try {
          start = LocalTime.parse(parts[0], SCHEDULE_TIME_FORMATTER);
          end = LocalTime.parse(parts[1], SCHEDULE_TIME_FORMATTER);
        } catch (DateTimeParseException error) {
          log.warning(
              "Ignoring auto-schedule scene '" + rawKey + "': invalid time range " + rawTime);
          continue;
        }
      }

      var weekdays = EnumSet.noneOf(DayOfWeek.class);
      var invalidWeekday = false;
      for (var rawDay : sub.getStringList("weekdays")) {
        var day = parseWeekday(rawDay);
        if (day == null) {
          log.warning("Ignoring auto-schedule scene '" + rawKey + "': invalid weekday " + rawDay);
          invalidWeekday = true;
          break;
        }
        weekdays.add(day);
      }
      if (invalidWeekday) {
        continue;
      }

      var minOnline = Math.max(0, sub.getInt("min-online", 0));
      var maxOnline = sub.contains("max-online") ? sub.getInt("max-online", -1) : -1;
      if (maxOnline < 0) {
        maxOnline = -1;
      }
      if (maxOnline >= 0 && maxOnline < minOnline) {
        log.warning(
            "Ignoring auto-schedule scene '" + rawKey + "': max-online is lower than min-online");
        continue;
      }
      var minTps = sub.contains("min-tps") ? sub.getDouble("min-tps", -1D) : -1D;
      var maxTps = sub.contains("max-tps") ? sub.getDouble("max-tps", -1D) : -1D;
      if (minTps < 0) {
        minTps = -1D;
      }
      if (maxTps < 0) {
        maxTps = -1D;
      }
      if (minTps >= 0 && maxTps >= 0 && minTps > maxTps) {
        log.warning(
            "Ignoring auto-schedule scene '" + rawKey + "': min-tps is higher than max-tps");
        continue;
      }

      result.put(
          key,
          new AutoScheduleScene(
              key, profile, start, end, weekdays, minOnline, maxOnline, minTps, maxTps));
    }
    return Collections.unmodifiableMap(result);
  }

  private static @Nullable DayOfWeek parseWeekday(@Nullable String raw) {
    if (raw == null) {
      return null;
    }
    return switch (raw.trim().toUpperCase(Locale.ROOT)) {
      case "MON", "MONDAY" -> DayOfWeek.MONDAY;
      case "TUE", "TUESDAY" -> DayOfWeek.TUESDAY;
      case "WED", "WEDNESDAY" -> DayOfWeek.WEDNESDAY;
      case "THU", "THURSDAY" -> DayOfWeek.THURSDAY;
      case "FRI", "FRIDAY" -> DayOfWeek.FRIDAY;
      case "SAT", "SATURDAY" -> DayOfWeek.SATURDAY;
      case "SUN", "SUNDAY" -> DayOfWeek.SUNDAY;
      default -> null;
    };
  }

  private @Nullable Duration getLifespan(@NotNull FileConfiguration file) {
    var minutes = file.getLong("lifespan");
    if (minutes <= 0) {
      return null;
    }
    return Duration.ofMinutes(minutes);
  }

  private @NotNull Pattern getNamePattern(@NotNull FileConfiguration file) {
    try {
      return Pattern.compile(file.getString("name-pattern", defaultNameChars));
    } catch (PatternSyntaxException e) {
      log.warning("Invalid name-pattern: " + file.getString("name-chars"));
      return Pattern.compile(defaultNameChars);
    }
  }

  private @NotNull String getNameTemplate(@NotNull FileConfiguration file) {
    var tmpl = file.getString("name-template", "");
    if (tmpl.startsWith("-") || tmpl.startsWith("@")) {
      log.warning("Invalid name template: " + this.nameTemplate);
      return "";
    }
    return tmpl;
  }

  private @NotNull PreventKicking getPreventKicking(@NotNull FileConfiguration file) {
    if (file.getBoolean("prevent-kicked-on-spawning", false)) {
      log.warning(
          "prevent-kicked-on-spawning is deprecated which will be removed at 0.4.0, use"
              + " prevent-kick instead");
      return PreventKicking.ON_SPAWNING;
    }

    if (file.isConfigurationSection("prevent-kicking")) {
      return ConfigUtils.getEnum(
          file, "prevent-kicking.mode", PreventKicking.class, PreventKicking.ON_SPAWNING);
    }
    // 兼容旧版 prevent-kicking: ON_SPAWNING 标量写法
    var legacy = file.getString("prevent-kicking");
    if (legacy != null && !legacy.isBlank()) {
      try {
        return PreventKicking.valueOf(legacy.trim().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException e) {
        log.warning("Invalid prevent-kicking mode '" + legacy + "', using ON_SPAWNING");
      }
    }
    return PreventKicking.ON_SPAWNING;
  }

  private @NotNull List<String> getPreventKickingIgnoreReasons(@NotNull FileConfiguration file) {
    if (!file.isConfigurationSection("prevent-kicking")) {
      return List.of();
    }
    var raw = file.getStringList("prevent-kicking.ignore-reasons");
    if (raw.isEmpty()) {
      return List.of();
    }
    return raw.stream()
        .filter(Objects::nonNull)
        .map(String::trim)
        .filter(value -> !value.isEmpty())
        .map(value -> value.toLowerCase(Locale.ROOT))
        .distinct()
        .toList();
  }

  /** 解析 name-style 一次, 颜色与装饰共用 (原先两个方法各拆一遍同样的字符串) */
  private static String[] nameStyles(@NotNull FileConfiguration file) {
    return Objects.requireNonNullElse(file.getString("name-style"), "").split(",\\s*");
  }

  private @NotNull NamedTextColor getNameStyleColor(String[] styles) {
    var color = NamedTextColor.WHITE;
    for (var style : styles) {
      var c = NamedTextColor.NAMES.value(style);
      if (c != null) {
        color = c;
      }
    }
    return color;
  }

  private @NotNull List<TextDecoration> getNameStyleDecorations(String[] styles) {
    var decorations = new ArrayList<TextDecoration>();
    for (var style : styles) {
      var decoration = TextDecoration.NAMES.value(style);
      if (decoration != null) {
        decorations.add(decoration);
      }
    }
    return decorations;
  }

  /** 读取 http-admin 某个接口的开关 (默认开启) */
  private static boolean interfaceEnabled(@NotNull FileConfiguration file, @NotNull String name) {
    return file.getBoolean("http-admin.interface." + name, true);
  }

  /** 解析细粒度 API Key 列表; 缺少字段、没有 endpoints 或重复的条目会被忽略并告警 */
  private static @NotNull List<HttpApiKey> parseHttpAdminKeys(@NotNull List<Map<?, ?>> rawKeys) {
    var keys = new ArrayList<HttpApiKey>();
    var names = new HashSet<String>();
    var tokens = new HashSet<String>();
    for (var raw : rawKeys) {
      if (raw == null) {
        continue;
      }
      var name = mapString(raw, "name");
      var token = mapString(raw, "token");
      if (name.isEmpty() || token.isEmpty()) {
        log.warning("http-admin.keys: ignoring entry with blank name or token");
        continue;
      }
      var endpoints = new HashSet<String>();
      if (raw.get("endpoints") instanceof List<?> list) {
        for (var item : list) {
          if (item instanceof String endpoint && !endpoint.isBlank()) {
            endpoints.add(endpoint.trim().toLowerCase(Locale.ROOT));
          }
        }
      }
      if (endpoints.isEmpty()) {
        log.warning("http-admin.keys: ignoring key '" + name + "' without endpoints");
        continue;
      }
      var blockedPlayers = new HashSet<String>();
      if (raw.get("blocked-players") instanceof List<?> list) {
        for (var item : list) {
          if (item instanceof String blocked && !blocked.isBlank()) {
            blockedPlayers.add(blocked.trim().toLowerCase(Locale.ROOT));
          }
        }
      }
      if (!names.add(name.toLowerCase(Locale.ROOT)) || !tokens.add(token)) {
        log.warning("http-admin.keys: ignoring duplicate key '" + name + "'");
        continue;
      }
      keys.add(new HttpApiKey(name, token, Set.copyOf(endpoints), Set.copyOf(blockedPlayers)));
    }
    return List.copyOf(keys);
  }

  private static @NotNull String mapString(@NotNull Map<?, ?> map, @NotNull String key) {
    return map.get(key) instanceof String value ? value.trim() : "";
  }

  /** 读取字符串列表并过滤掉 null / 空白项 (allowed-hosts、cors origins 都用这个) */
  private static @NotNull List<String> nonBlankList(
      @NotNull FileConfiguration file, @NotNull String key) {
    return file.getStringList(key).stream()
        .filter(value -> value != null && !value.isBlank())
        .toList();
  }
}
