package io.github.hello09x.fakeplayer.core.command.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.jorel.commandapi.executors.CommandArguments;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.compat.profile.SkinCompat;
import io.github.hello09x.fakeplayer.core.compat.skin.SkinsRestorerCompat;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.i18n.LangUtils;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerSkinManager;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerSkinRepository;
import io.github.hello09x.fakeplayer.core.repository.model.FakePlayerSkin;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class SkinBugFixTest {

  @BeforeAll
  static void setupMain() throws Exception {
    Main main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("SkinBugFixTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);
  }

  @Test
  void cooldownCheckAndMarkIsAtomicUnderConcurrency() throws Exception {
    try (MockedStatic<Platforms> platforms = mockStatic(Platforms.class)) {
      platforms.when(Platforms::skinCompat).thenReturn(mock(SkinCompat.class));
      var command = new SkinCommand(mock(FakeplayerSkinManager.class));
      Method m = SkinCommand.class.getDeclaredMethod("tryAcquireCooldown", CommandSender.class);
      m.setAccessible(true);

      CommandSender nonOp = mock(CommandSender.class);
      when(nonOp.isOp()).thenReturn(false);
      assertTrue((boolean) m.invoke(command, nonOp));
      assertFalse((boolean) m.invoke(command, nonOp), "second immediate call must be on cooldown");

      CommandSender other = mock(CommandSender.class);
      when(other.isOp()).thenReturn(false);
      var pool = Executors.newFixedThreadPool(16);
      var start = new CountDownLatch(1);
      var futures =
          java.util.stream.IntStream.range(0, 32)
              .mapToObj(
                  i ->
                      pool.submit(
                          () -> {
                            start.await();
                            return (boolean) m.invoke(command, other);
                          }))
              .toList();
      start.countDown();
      long successes = 0;
      for (var f : futures) {
        if (f.get()) {
          successes++;
        }
      }
      pool.shutdownNow();
      assertEquals(1L, successes, "exactly one concurrent request should pass cooldown");

      CommandSender op = mock(CommandSender.class);
      when(op.isOp()).thenReturn(true);
      assertTrue((boolean) m.invoke(command, op));
      assertTrue((boolean) m.invoke(command, op));
    }
  }

  @Test
  void onlineSkinNotifiesSenderAndOnlyRemembersOnSuccess() throws Exception {
    FakeplayerSkinManager skinManager = mock(FakeplayerSkinManager.class);
    SkinCommand command = new SkinCommand(skinManager);

    Player sender = mock(Player.class);
    Player fake = mock(Player.class);
    Player targetOffline = mock(Player.class);
    when(targetOffline.getName()).thenReturn("TargetName");
    when(targetOffline.getUniqueId()).thenReturn(UUID.randomUUID());

    CommandArguments args = mock(CommandArguments.class);
    when(args.get("name")).thenReturn(fake);
    when(args.get("player")).thenReturn(targetOffline);

    var futureSuccess = new CompletableFuture<Boolean>();
    var futureFail = new CompletableFuture<Boolean>();
    var futureError = new CompletableFuture<Boolean>();
    when(skinManager.useSkin(fake, targetOffline)).thenReturn(false);
    when(skinManager.useOnlineSkinAsync(fake, targetOffline))
        .thenReturn(futureSuccess, futureFail, futureError);

    try (MockedStatic<SkinsRestorerCompat> sr = mockStatic(SkinsRestorerCompat.class);
        MockedStatic<Schedulers> schedulers = mockStatic(Schedulers.class);
        MockedStatic<LangUtils> lang = mockStatic(LangUtils.class)) {
      sr.when(SkinsRestorerCompat::get).thenReturn(null);
      schedulers
          .when(() -> Schedulers.runFor(any(), any(), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                ((Runnable) inv.getArgument(2)).run();
                return mock(TaskHandle.class);
              });
      schedulers
          .when(() -> Schedulers.async(any(), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                ((Runnable) inv.getArgument(1)).run();
                return mock(TaskHandle.class);
              });

      when(sender.isOp()).thenReturn(true);

      command.skin(sender, args);
      futureSuccess.complete(true);
      lang.verify(
          () -> LangUtils.send(eq(sender), any(net.kyori.adventure.text.Component.class)),
          times(1));

      command.skin(sender, args);
      futureFail.complete(false);
      lang.verify(
          () -> LangUtils.send(eq(sender), any(net.kyori.adventure.text.Component.class)),
          times(2));

      command.skin(sender, args);
      futureError.completeExceptionally(new RuntimeException("mojang timeout"));
      lang.verify(
          () -> LangUtils.send(eq(sender), any(net.kyori.adventure.text.Component.class)),
          times(3));

      // 消息全部发给 sender, 从不发给假人本身
      lang.verify(
          () -> LangUtils.send(eq(fake), any(net.kyori.adventure.text.Component.class)), never());
      // rememberSkin 只在成功时写入一次, 失败与异常不写库
      verify(skinManager, times(1)).rememberSkin(sender, fake, targetOffline);
    }
  }

  @Test
  void useDefaultSkinQueriesRepositoryOffEntityThreadAndAppliesOnEntityThread() {
    try (MockedStatic<Platforms> platforms = mockStatic(Platforms.class)) {
      SkinCompat skinCompat = mock(SkinCompat.class);
      platforms.when(Platforms::skinCompat).thenReturn(skinCompat);
      FakeplayerSkinRepository repo = mock(FakeplayerSkinRepository.class);
      FakeplayerConfig config = mock(FakeplayerConfig.class);
      var skinManager = new FakeplayerSkinManager(repo, config);

      Player creator = mock(Player.class);
      Player to = mock(Player.class);
      UUID creatorId = UUID.randomUUID();
      UUID toId = UUID.randomUUID();
      UUID skinTargetId = UUID.randomUUID();
      when(creator.getUniqueId()).thenReturn(creatorId);
      when(to.getUniqueId()).thenReturn(toId);
      when(to.getName()).thenReturn("Bot");

      OfflinePlayer targetOffline = mock(OfflinePlayer.class);
      AtomicBoolean inAsync = new AtomicBoolean(false);
      AtomicBoolean inEntity = new AtomicBoolean(false);
      AtomicBoolean jdbcInAsync = new AtomicBoolean(false);
      AtomicBoolean applyInEntity = new AtomicBoolean(false);

      try (MockedStatic<Schedulers> schedulers = mockStatic(Schedulers.class);
          MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
        bukkit.when(() -> Bukkit.getOfflinePlayer(skinTargetId)).thenReturn(targetOffline);
        when(repo.selectByCreatorIdAndPlayerId(creatorId, toId))
            .thenAnswer(
                inv -> {
                  jdbcInAsync.set(inAsync.get());
                  return new FakePlayerSkin(toId, creatorId, skinTargetId);
                });
        when(skinCompat.apply(eq(to), eq(targetOffline)))
            .thenAnswer(
                inv -> {
                  applyInEntity.set(inEntity.get());
                  return true;
                });
        schedulers
            .when(() -> Schedulers.async(any(), any(Runnable.class)))
            .thenAnswer(
                inv -> {
                  Runnable r = inv.getArgument(1);
                  inAsync.set(true);
                  try {
                    r.run();
                  } finally {
                    inAsync.set(false);
                  }
                  return mock(TaskHandle.class);
                });
        schedulers
            .when(
                () ->
                    Schedulers.entity(
                        any(), any(org.bukkit.entity.Entity.class), any(Runnable.class)))
            .thenAnswer(
                inv -> {
                  Runnable r = inv.getArgument(2);
                  inEntity.set(true);
                  try {
                    r.run();
                  } finally {
                    inEntity.set(false);
                  }
                  return mock(TaskHandle.class);
                });

        skinManager.useDefaultSkin(creator, to);
      }

      assertTrue(jdbcInAsync.get(), "skin repository query must run in async scheduler");
      assertTrue(applyInEntity.get(), "cached skin apply must run on entity scheduler");
      verify(skinCompat).apply(to, targetOffline);
    }
  }
}
