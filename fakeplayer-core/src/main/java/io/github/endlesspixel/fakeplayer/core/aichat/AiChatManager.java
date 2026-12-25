package io.github.endlesspixel.fakeplayer.core.aichat;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.economy.EconomyService;
import io.github.hello09x.fakeplayer.core.entity.Fakeplayer;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.feature.FakeplayerFeatureManager;
import io.github.hello09x.fakeplayer.core.repository.model.Feature;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 组织假人的 AI 对话: 维护每个假人的上下文、驱动持续的发言任务 */
@Singleton
public class AiChatManager {

  private static final Logger log = Main.getInstance().getLogger();

  private final AiChatConfig config;
  private final AiChatHistoryStore historyStore;
  private final AiChatCorpusStore corpusStore;
  private final AiChatClient client;
  private final NMSBridge bridge;
  private final FakeplayerList fakeplayerList;
  private final FakeplayerFeatureManager featureManager;
  private final EconomyService economy;
  private final FakeplayerConfig globalConfig;

  private final AtomicLong lastAutoReplyAt = new AtomicLong(0);

  private final Map<UUID, Deque<ChatMessage>> histories = new ConcurrentHashMap<>();

  private final Map<UUID, TaskHandle> tasks = new ConcurrentHashMap<>();

  private final Map<UUID, Long> inFlight = new ConcurrentHashMap<>();

  /** Incremented by forget() so an already scheduled completion cannot resurrect history. */
  private final Map<UUID, Long> versions = new ConcurrentHashMap<>();

  private final AtomicLong requestSequence = new AtomicLong();

  private final AtomicBoolean summarizing = new AtomicBoolean(false);

  private static final int MAX_RECENT_CHATS = 50;

  private final Deque<String> recentChats = new ArrayDeque<>();

  @Inject
  public AiChatManager(
      AiChatConfig config,
      AiChatHistoryStore historyStore,
      AiChatCorpusStore corpusStore,
      AiChatClient client,
      NMSBridge bridge,
      FakeplayerList fakeplayerList,
      FakeplayerFeatureManager featureManager,
      EconomyService economy,
      FakeplayerConfig globalConfig) {
    this.config = config;
    this.historyStore = historyStore;
    this.corpusStore = corpusStore;
    this.client = client;
    this.bridge = bridge;
    this.fakeplayerList = fakeplayerList;
    this.featureManager = featureManager;
    this.economy = economy;
    this.globalConfig = globalConfig;
  }

  /** 让假人说一句 (target 为空时发到公共聊天) */
  public void say(@NotNull Player fake, @Nullable Player target) {
    this.generate(fake, target, target);
  }

  /** 记录一条公共聊天, 供后续生成时参考 */
  public void recordChat(@NotNull String speaker, @NotNull String message) {
    if (config.getRecentChatLines() <= 0 || message.isBlank()) {
      return;
    }
    synchronized (this.recentChats) {
      this.recentChats.addLast(speaker + ": " + message);
      while (this.recentChats.size() > MAX_RECENT_CHATS) {
        this.recentChats.removeFirst();
      }
    }
  }

  /** 玩家发言时调用: 内容像样、冷却已过且随机命中才会让某个假人接一句 */
  public void onPlayerChat(@NotNull Player speaker, @NotNull String message) {
    if (!config.isChatObserved()) {
      return;
    }
    if (this.isFake(speaker)) {
      // 假人自己的发言不参与触发, 避免自问自答
      return;
    }

    this.recordChat(speaker.getName(), message);
    var needMeaning = config.isAutoReplyEnabled() || config.isLearningEnabled();
    var meaningful = needMeaning && this.isMeaningful(message);
    this.learnChat(speaker.getName(), message, meaningful);

    if (!config.isAutoReplyEnabled() || !meaningful || !this.tryAcquireAutoReply()) {
      return;
    }

    var fake = this.pickFakeplayer();
    if (fake != null) {
      this.generate(fake, null, speaker);
    }
  }

  private boolean isFake(@NotNull Player player) {
    return this.fakeplayerList.getByUUID(player.getUniqueId()) != null;
  }

  /** 过滤掉「1」「?」「哈哈哈哈」这类不值得接话的消息 */
  private boolean isMeaningful(@NotNull String message) {
    var text = message.trim();
    if (text.length() < config.getAutoReplyMinLength()
        || text.length() > config.getAutoReplyMaxLength()) {
      return false;
    }

    long alphanumeric = text.codePoints().filter(Character::isLetterOrDigit).count();
    if (alphanumeric * 2 < text.length()) {
      // 大半是符号或表情
      return false;
    }

    long distinct = text.codePoints().distinct().count();
    return distinct * 3 >= text.length();
  }

  /** 采集语料: 复用接话的过滤思路, 但不受 recent-chat-lines 与接话概率影响。 */
  private void learnChat(@NotNull String speaker, @NotNull String message, boolean meaningful) {
    if (!config.isLearningEnabled() || !meaningful) {
      return;
    }
    if (this.corpusStore.ingest(speaker, message)) {
      this.maybeSummarize();
    }
  }

  /** 累积到阈值后异步调用当前模型把原文总结成语料片段。 */
  private void maybeSummarize() {
    if (!this.summarizing.compareAndSet(false, true)) {
      return;
    }
    var model = config.resolveActiveModel();
    if (model == null || model.resolveApiKey() == null) {
      this.summarizing.set(false);
      return;
    }
    var batch = this.corpusStore.drainRawForSummary();
    if (batch.isEmpty()) {
      this.summarizing.set(false);
      return;
    }

    var messages = new ArrayList<ChatMessage>();
    messages.add(
        ChatMessage.system(
            "你是语料整理助手。把下面的 Minecraft 服务器聊天记录整理成若干条"
                + "简短、客观、可复用的事实或问答片段, 每行一条, 不要编号, 不要解释。"
                + "过滤掉无意义内容和隐私信息。"));
    for (var entry : batch) {
      messages.add(ChatMessage.user(entry.speaker() + ": " + entry.text()));
    }

    this.client
        .complete(config, model, messages)
        .whenComplete(
            (completion, error) -> {
              try {
                if (error != null || completion == null || completion.content().isBlank()) {
                  this.corpusStore.restoreRaw(batch);
                  log.warning("AI 语料总结失败: " + (error == null ? "空结果" : rootMessage(error)));
                  return;
                }
                var lines =
                    completion
                        .content()
                        .lines()
                        .map(String::trim)
                        .filter(line -> !line.isEmpty())
                        .toList();
                if (lines.isEmpty()) {
                  this.corpusStore.restoreRaw(batch);
                  return;
                }
                var summarized = new ArrayList<AiChatCorpusStore.Entry>();
                var fingerprints =
                    batch.stream().map(AiChatCorpusStore.Entry::fingerprint).toList();
                for (var i = 0; i < lines.size(); i++) {
                  // 每条摘要关联一条原文指纹以保留去重; 摘要多于原文时复用最后一条
                  var fingerprint = fingerprints.get(Math.min(i, fingerprints.size() - 1));
                  summarized.add(
                      new AiChatCorpusStore.Entry("summary", "AI", lines.get(i), fingerprint));
                }
                this.corpusStore.applySummaries(summarized);
              } catch (RuntimeException e) {
                this.corpusStore.restoreRaw(batch);
                log.warning("AI 语料总结处理失败: " + rootMessage(e));
              } finally {
                this.summarizing.set(false);
              }
            });
  }

  private boolean tryAcquireAutoReply() {
    var now = System.currentTimeMillis();
    var last = this.lastAutoReplyAt.get();
    if (now - last < config.getAutoReplyCooldownSeconds() * 1000L) {
      return false;
    }
    if (ThreadLocalRandom.current().nextDouble() >= config.getAutoReplyChance()) {
      return false;
    }
    return this.lastAutoReplyAt.compareAndSet(last, now);
  }

  private @Nullable Player pickFakeplayer() {
    var candidates =
        this.fakeplayerList.getAll().stream()
            .map(Fakeplayer::getPlayer)
            .filter(player -> player.isOnline() && player.isValid() && !player.isDead())
            .toList();
    if (candidates.isEmpty()) {
      return null;
    }
    return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
  }

  /** 让假人持续发言, 直到 {@link #stop(Player)} */
  public void start(
      @NotNull Player fake, @Nullable Player target, @Nullable Integer intervalTicks) {
    this.stop(fake);

    var ticks = intervalTicks == null ? config.getIntervalTicks() : Math.max(1, intervalTicks);
    var task =
        Schedulers.entityTimer(
            Main.getInstance(), fake, ticks, ticks, () -> this.generate(fake, target, target));
    if (task != null) {
      this.tasks.put(fake.getUniqueId(), task);
    }

    this.generate(fake, target, target);
  }

  /**
   * @return 是否真的有正在运行的持续发言任务
   */
  public boolean stop(@NotNull Player fake) {
    var task = this.tasks.remove(fake.getUniqueId());
    if (task == null) {
      return false;
    }
    task.cancel();
    return true;
  }

  public void forget(@NotNull Player fake) {
    var id = fake.getUniqueId();
    this.stop(fake);
    this.versions.merge(id, 1L, Long::sum);
    this.inFlight.remove(id);
    this.histories.remove(id);
    this.historyStore.delete(id);
  }

  private void generate(
      @NotNull Player fake, @Nullable Player target, @Nullable Player questioner) {
    var model = config.resolveActiveModel();
    if (model == null) {
      return;
    }
    var apiKey = model.resolveApiKey();
    if (apiKey == null) {
      return;
    }

    var payer = this.resolvePayer(fake, questioner);
    var maxCost = this.estimateMaxCost();
    if (!economy.canAfford(payer, maxCost, Bukkit.getPlayerExact(payer))) {
      return;
    }

    if (fake.isDead()) {
      return;
    }

    var id = fake.getUniqueId();
    var token = this.requestSequence.incrementAndGet();
    if (this.inFlight.putIfAbsent(id, token) != null) {
      // 上一次请求还没回来, 直接跳过这一轮, 避免请求堆积
      return;
    }
    if (!fake.isOnline() || fake.isDead()) {
      this.inFlight.remove(id, token);
      return;
    }
    var version = this.versions.getOrDefault(id, 0L);
    if (!Long.valueOf(token).equals(this.inFlight.get(id))) {
      return;
    }

    var cached = this.histories.get(id);
    if (cached == null) {
      var loaded = this.historyStore.load(id);
      var existing = this.histories.putIfAbsent(id, loaded);
      cached = existing == null ? loaded : existing;
    }
    final Deque<ChatMessage> history = cached;
    var turn = config.getTurnPrompt().replace("{name}", fake.getName());

    var messages = new ArrayList<ChatMessage>();
    messages.add(ChatMessage.system(config.getSystemPrompt().replace("{name}", fake.getName())));

    var recent = this.recentChatSnapshot();
    if (!recent.isEmpty()) {
      messages.add(ChatMessage.system("最近的公共聊天记录:\n" + String.join("\n", recent)));
    }

    if (config.isLearningEnabled() && config.getLearningRecallLines() > 0) {
      var query = recent.isEmpty() ? turn : recent.get(recent.size() - 1);
      var recalled = this.corpusStore.search(query, config.getLearningRecallLines());
      if (!recalled.isEmpty()) {
        messages.add(ChatMessage.system("已知的服务器相关讯息:\n- " + String.join("\n- ", recalled)));
      }
    }

    synchronized (history) {
      messages.addAll(history);
    }

    final CompletableFuture<AiChatCompletion> pending;
    try {
      pending =
          this.appendInventoryContext(messages, fake, questioner)
              .thenApply(
                  ignored -> {
                    messages.add(ChatMessage.user(turn));
                    return messages;
                  })
              .thenCompose(all -> this.client.complete(config, model, all));
    } catch (RuntimeException e) {
      // 同步抛出的异常 (例如构造请求体时出错) 也要归还 inFlight, 否则这个假人再也不会开口
      this.inFlight.remove(id, token);
      log.warning("假人 %s 的 AI 对话请求无法发出: %s".formatted(fake.getName(), rootMessage(e)));
      return;
    }

    final long requestVersion = version;
    pending.whenComplete(
        (completion, error) -> {
          if (error != null) {
            this.inFlight.remove(id, token);
            log.warning("假人 %s 的 AI 对话请求失败: %s".formatted(fake.getName(), rootMessage(error)));
            return;
          }
          if (!this.isCurrent(id, requestVersion, token)) {
            this.inFlight.remove(id, token);
            return;
          }
          var reply = completion.content();
          if (reply.isBlank()) {
            this.inFlight.remove(id, token);
            return;
          }

          var cost = this.actualCost(completion);
          try {
            Schedulers.runFor(
                Main.getInstance(),
                fake,
                () -> {
                  try {
                    if (!this.isCurrent(id, requestVersion, token)) {
                      return;
                    }
                    if (!economy.charge(payer, cost)) {
                      return;
                    }
                    synchronized (history) {
                      history.addLast(ChatMessage.user(turn));
                      history.addLast(ChatMessage.assistant(reply));
                      this.trim(history);
                      this.historyStore.save(id, history);
                    }
                    this.deliver(fake, target, reply);
                  } finally {
                    this.inFlight.remove(id, token);
                  }
                });
          } catch (RuntimeException e) {
            this.inFlight.remove(id, token);
            log.warning("假人 %s 的 AI 对话回复无法投递: %s".formatted(fake.getName(), rootMessage(e)));
          }
        });
  }

  private boolean isCurrent(@NotNull UUID id, long version, long token) {
    return this.versions.getOrDefault(id, 0L) == version
        && Long.valueOf(token).equals(this.inFlight.get(id));
  }

  private @NotNull CompletableFuture<Void> appendInventoryContext(
      @NotNull List<ChatMessage> messages, @NotNull Player fake, @Nullable Player questioner) {
    CompletableFuture<String> fakeSummary = CompletableFuture.completedFuture(null);
    if (config.isInventoryContextFakeplayer() && this.allowsFakeInventory(fake)) {
      fakeSummary = Schedulers.callEntity(Main.getInstance(), fake, () -> inventorySummary(fake));
    }

    CompletableFuture<String> questionerSummary = CompletableFuture.completedFuture(null);
    if (config.isInventoryContextQuestioner()
        && questioner != null
        && questioner.isOnline()
        && featureManager.getFeature(questioner, Feature.aichat_questioner_inventory).asBoolean()) {
      questionerSummary =
          Schedulers.callEntity(Main.getInstance(), questioner, () -> inventorySummary(questioner));
    }

    return fakeSummary
        .exceptionally(error -> null)
        .thenAcceptBoth(
            questionerSummary.exceptionally(error -> null),
            (fakeText, questionerText) -> {
              if (fakeText != null) {
                messages.add(ChatMessage.system("假人的背包物品: " + fakeText));
              }
              if (questionerText != null) {
                messages.add(ChatMessage.system("提问玩家的背包物品: " + questionerText));
              }
            });
  }

  private boolean allowsFakeInventory(@NotNull Player fake) {
    var owner = fakeplayerList.getByUUID(fake.getUniqueId());
    if (owner == null || !(owner.getCreator() instanceof Player creator)) {
      // 控制台创建的假人没有个人配置, 只由全局开关决定
      return true;
    }
    return featureManager.getFeature(creator, Feature.aichat_fake_inventory).asBoolean();
  }

  private static @NotNull String inventorySummary(@NotNull Player player) {
    var counts = new LinkedHashMap<String, Integer>();
    for (var item : player.getInventory().getContents()) {
      if (item == null || item.getType().isAir()) {
        continue;
      }
      counts.merge(item.getType().getKey().getKey(), item.getAmount(), Integer::sum);
    }
    if (counts.isEmpty()) {
      return "空";
    }
    return counts.entrySet().stream()
        .map(entry -> entry.getKey() + " x" + entry.getValue())
        .collect(Collectors.joining(", "));
  }

  private @NotNull List<String> recentChatSnapshot() {
    var limit = config.getRecentChatLines();
    if (limit <= 0) {
      return List.of();
    }
    synchronized (this.recentChats) {
      var all = new ArrayList<>(this.recentChats);
      return all.subList(Math.max(0, all.size() - limit), all.size());
    }
  }

  private @NotNull String resolvePayer(@NotNull Player fake, @Nullable Player questioner) {
    if (questioner != null) {
      return questioner.getName();
    }
    var owner = this.fakeplayerList.getByUUID(fake.getUniqueId());
    return owner == null ? "" : owner.getCreator().getName();
  }

  private double estimateMaxCost() {
    var flat = globalConfig.getEconomyAichatFlat();
    if (flat > 0) {
      return flat;
    }
    var maxTokens = Math.max(1, config.getMaxTokens() > 0 ? config.getMaxTokens() : 1024);
    return maxTokens
        / 1000.0
        * Math.max(
            globalConfig.getEconomyAichatPromptPer1k(),
            globalConfig.getEconomyAichatCompletionPer1k());
  }

  private double actualCost(@NotNull AiChatCompletion completion) {
    var flat = globalConfig.getEconomyAichatFlat();
    if (flat > 0) {
      return flat;
    }
    return completion.promptTokens() / 1000.0 * globalConfig.getEconomyAichatPromptPer1k()
        + completion.completionTokens() / 1000.0 * globalConfig.getEconomyAichatCompletionPer1k();
  }

  private void trim(@NotNull Deque<ChatMessage> history) {
    var limit = config.getMaxContext();
    if (limit <= 0) {
      history.clear();
      return;
    }
    while (history.size() > limit * 2) {
      history.removeFirst();
    }
  }

  private void deliver(@NotNull Player fake, @Nullable Player target, @NotNull String message) {
    if (!fake.isOnline() || !fake.isValid()) {
      return;
    }

    if (target != null) {
      if (!target.isOnline()) {
        return;
      }
      // 模型输出先转成组件再塞进格式串: 既能显示 Markdown 对应的样式,
      // 又不会让模型写的 <red> / <click:...> 被当成 MiniMessage 标签执行
      var format =
          config
              .getPrivateFormat()
              .replace("{name}", fake.getName())
              .replace("{message}", "<message>");
      target.sendMessage(
          MiniMessage.miniMessage()
              .deserialize(
                  format, Placeholder.component("message", MarkdownRenderer.toComponent(message))));
      return;
    }

    // 公共聊天走 Player#chat, 只接受字符串, 所以退化成去掉标记的纯文本
    var setting = ActionSetting.once();
    setting.message = MarkdownRenderer.toPlainText(message);
    this.bridge.createAction(fake, ActionType.SAY, setting).tick();
  }

  private static @NotNull String rootMessage(@NotNull Throwable error) {
    var cause = error;
    while (cause.getCause() != null) {
      cause = cause.getCause();
    }
    return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
  }
}
