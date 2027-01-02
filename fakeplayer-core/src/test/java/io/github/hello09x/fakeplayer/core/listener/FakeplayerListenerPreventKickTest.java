package io.github.hello09x.fakeplayer.core.listener;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.endlesspixel.fakeplayer.core.http.HttpEventManager;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.config.PreventKicking;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.repository.FakeplayerProfileRepository;
import io.github.hello09x.fakeplayer.core.repository.UsedIdRepository;
import java.lang.reflect.Field;
import java.util.List;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerKickEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FakeplayerListenerPreventKickTest {

  private FakeplayerConfig config;
  private FakeplayerManager manager;
  private FakeplayerListener listener;
  private Player player;

  @BeforeEach
  void setup() throws Exception {
    var main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("FakeplayerListenerPreventKickTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);

    config = mock(FakeplayerConfig.class);
    manager = mock(FakeplayerManager.class);
    when(config.getPreventKicking()).thenReturn(PreventKicking.ON_SPAWNING);
    when(config.getPreventKickingIgnoreReasons()).thenReturn(List.of());
    player = mock(Player.class);
    when(player.getName()).thenReturn("Bot");
    when(manager.isNotFake(player)).thenReturn(false);
    listener =
        new FakeplayerListener(
            manager,
            mock(UsedIdRepository.class),
            mock(FakeplayerProfileRepository.class),
            config,
            mock(HttpEventManager.class));
  }

  private PlayerKickEvent kickEvent(String reason) {
    var event = mock(PlayerKickEvent.class);
    when(event.getPlayer()).thenReturn(player);
    when(event.reason()).thenReturn(Component.text(reason));
    return event;
  }

  @Test
  void matchesIgnoreReasonsCaseInsensitivelyAndTrimsKeywords() {
    assertTrue(
        FakeplayerListener.matchesIgnoreReason(
            "Login Timeout while connecting", List.of("  login timeout ")));
    assertTrue(
        FakeplayerListener.matchesIgnoreReason(
            "failed to inject into a channel", List.of("FAILED TO INJECT")));
    assertFalse(
        FakeplayerListener.matchesIgnoreReason("Kicked by admin", List.of("login timeout")));
    assertFalse(FakeplayerListener.matchesIgnoreReason(null, List.of("login timeout")));
    assertFalse(FakeplayerListener.matchesIgnoreReason("anything", List.of("  ", "")));
    assertFalse(FakeplayerListener.matchesIgnoreReason("anything", null));
  }

  @Test
  void ignoreReasonCancelsKickOutsideSpawningWindowInOnSpawningMode() {
    when(config.getPreventKicking()).thenReturn(PreventKicking.ON_SPAWNING);
    when(config.getPreventKickingIgnoreReasons())
        .thenReturn(List.of("failed to inject into a channel"));
    var event = kickEvent("failed to inject into a channel");

    listener.preventKicking(event);

    verify(event).setCancelled(true);
  }

  @Test
  void ignoreReasonCancelsKickInAlwaysMode() {
    when(config.getPreventKicking()).thenReturn(PreventKicking.ALWAYS);
    when(config.getPreventKickingIgnoreReasons()).thenReturn(List.of("登录超时"));
    var event = kickEvent("登录超时，请重新连接");

    listener.preventKicking(event);

    verify(event).setCancelled(true);
  }

  @Test
  void neverModeDoesNotIgnoreByKeyword() {
    when(config.getPreventKicking()).thenReturn(PreventKicking.NEVER);
    when(config.getPreventKickingIgnoreReasons()).thenReturn(List.of("login timeout"));
    var event = kickEvent("login timeout");

    listener.preventKicking(event);

    verify(event, never()).setCancelled(anyBoolean());
  }

  @Test
  void ownRemovalReasonPrefixWinsOverIgnoreReasons() {
    when(config.getPreventKicking()).thenReturn(PreventKicking.ALWAYS);
    when(config.getPreventKickingIgnoreReasons()).thenReturn(List.of("login timeout"));
    var event = kickEvent(FakeplayerManager.REMOVAL_REASON_PREFIX + " login timeout");

    listener.preventKicking(event);

    verify(event, never()).setCancelled(anyBoolean());
  }

  @Test
  void realPlayersAndUnmatchedReasonsAreNotCancelled() {
    when(config.getPreventKicking()).thenReturn(PreventKicking.ON_SPAWNING);
    when(config.getPreventKickingIgnoreReasons()).thenReturn(List.of("login timeout"));
    var event = kickEvent("Kicked by admin");
    listener.preventKicking(event);
    verify(event, never()).setCancelled(anyBoolean());

    when(manager.isNotFake(player)).thenReturn(true);
    var realPlayerEvent = kickEvent("login timeout");
    listener.preventKicking(realPlayerEvent);
    verify(realPlayerEvent, never()).setCancelled(anyBoolean());
  }

  @Test
  void alwaysModeStillCancelsUnmatchedReason() {
    when(config.getPreventKicking()).thenReturn(PreventKicking.ALWAYS);
    when(config.getPreventKickingIgnoreReasons()).thenReturn(List.of("login timeout"));
    var event = kickEvent("Kicked by admin");

    listener.preventKicking(event);

    verify(event).setCancelled(true);
  }
}
