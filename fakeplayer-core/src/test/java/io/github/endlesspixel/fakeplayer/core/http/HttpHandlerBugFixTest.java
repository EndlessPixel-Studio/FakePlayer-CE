package io.github.endlesspixel.fakeplayer.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.inject.Injector;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.endlesspixel.fakeplayer.core.manager.AutoScheduleManager;
import io.github.endlesspixel.fakeplayer.core.manager.TpsAdaptiveLimitManager;
import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.api.platform.ServerPlatform;
import io.github.hello09x.fakeplayer.api.platform.TaskHandle;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.economy.EconomyService;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerPingSetter;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerTabTeamManager;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.packet.PacketFakeplayerManager;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.script.ScriptConfig;
import io.github.hello09x.fakeplayer.core.script.ScriptManager;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import io.github.hello09x.fakeplayer.core.util.WalkUtils;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class HttpHandlerBugFixTest {

  private Main main;
  private FakeplayerManager manager;
  private FakeplayerConfig config;
  private ActionManager actionManager;
  private NMSBridge bridge;
  private FakeplayerPingSetter pingSetter;
  private PluginTranslator translator;
  private AiChatConfig aiChatConfig;

  @BeforeEach
  void setup() throws Exception {
    main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("HttpHandlerBugFixTest"));
    Field instance = Main.class.getDeclaredField("instance");
    instance.setAccessible(true);
    instance.set(null, main);

    manager = mock(FakeplayerManager.class);
    config = mock(FakeplayerConfig.class);
    actionManager = mock(ActionManager.class);
    bridge = mock(NMSBridge.class);
    pingSetter = mock(FakeplayerPingSetter.class);
    translator = mock(PluginTranslator.class);
    aiChatConfig = mock(AiChatConfig.class);
  }

  private static final class CapturingExchange implements Exchange {
    private final URI uri;
    private int status = -1;
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();

    CapturingExchange(String uri) {
      this.uri = URI.create(uri);
    }

    @Override
    public String getRequestMethod() {
      return "POST";
    }

    @Override
    public URI getRequestURI() {
      return uri;
    }

    @Override
    public String getRequestHeader(String name) {
      return null;
    }

    @Override
    public InetSocketAddress getRemoteAddress() {
      return new InetSocketAddress("127.0.0.1", 12345);
    }

    @Override
    public void addResponseHeader(String name, String value) {}

    @Override
    public void sendResponseHeaders(int status, long contentLength) {
      this.status = status;
    }

    @Override
    public OutputStream getResponseBody() {
      return body;
    }

    @Override
    public void close() {}

    String bodyText() {
      return body.toString(StandardCharsets.UTF_8);
    }
  }

  private static void stubInlineSchedulers(MockedStatic<Schedulers> schedulers) {
    schedulers
        .when(
            () ->
                Schedulers.entity(any(), any(org.bukkit.entity.Entity.class), any(Runnable.class)))
        .thenAnswer(
            inv -> {
              Runnable r = inv.getArgument(2);
              r.run();
              return mock(TaskHandle.class);
            });
    schedulers
        .when(() -> Schedulers.callGlobal(any(), any(java.util.concurrent.Callable.class)))
        .thenAnswer(
            inv -> {
              java.util.concurrent.Callable<?> c = inv.getArgument(1);
              try {
                return CompletableFuture.completedFuture(c.call());
              } catch (Throwable t) {
                var failed = new CompletableFuture<Object>();
                failed.completeExceptionally(t);
                return failed;
              }
            });
  }

  private HttpActionHandler actionHandler() {
    return new HttpActionHandler(
        manager,
        config,
        actionManager,
        bridge,
        mock(FakeplayerList.class),
        pingSetter,
        translator,
        mock(AiChatManager.class),
        aiChatConfig,
        mock(ScriptManager.class));
  }

  private HttpPlayerHandler playerHandler() {
    return new HttpPlayerHandler(
        manager,
        config,
        actionManager,
        bridge,
        mock(FakeplayerList.class),
        pingSetter,
        translator,
        mock(AiChatManager.class),
        aiChatConfig);
  }

  @Test
  void lookRejectsNonFiniteAtCoordinates() throws Exception {
    when(config.isHttpAdminLook()).thenReturn(true);
    var fake = mock(Player.class);
    when(manager.get("Bot")).thenReturn(fake);
    var handler = actionHandler();

    for (String bad : List.of("NaN,0,0", "Infinity,64,0", "0,-Infinity,0")) {
      var ex = new CapturingExchange("http://localhost/look?name=Bot&at=" + bad);
      handler.handleLook(ex);
      assertEquals(400, ex.status, bad);
    }
    verify(bridge, never()).fromPlayer(any());
  }

  @Test
  void spigotTeleportReturns500WhenTeleportReturnsFalse() throws Exception {
    when(config.isHttpAdminTeleport()).thenReturn(true);
    var fake = mock(Player.class);
    var world = mock(World.class);
    when(fake.getWorld()).thenReturn(world);
    when(fake.getLocation()).thenReturn(new Location(world, 0, 64, 0));
    when(fake.teleport(any(Location.class))).thenReturn(false);
    when(manager.get("Bot")).thenReturn(fake);

    ServerPlatform platform = mock(ServerPlatform.class);
    when(platform.isPaper()).thenReturn(false);

    try (MockedStatic<Schedulers> schedulers = mockStatic(Schedulers.class);
        MockedStatic<Platforms> platforms = mockStatic(Platforms.class)) {
      stubInlineSchedulers(schedulers);
      platforms.when(Platforms::current).thenReturn(platform);

      var ex = new CapturingExchange("http://localhost/teleport?name=Bot&x=1&y=64&z=1");
      actionHandler().handleTeleport(ex);
      assertEquals(500, ex.status, ex.bodyText());
      assertTrue(ex.bodyText().contains("Teleport failed or was cancelled"), ex.bodyText());
    }
  }

  @Test
  void handleReloadRunsOnGlobalThreadAndReloadsAllConfigs() throws Exception {
    when(config.isHttpAdminReload()).thenReturn(true);
    when(config.isConfigFileOutOfDate()).thenReturn(false);
    var economy = mock(EconomyService.class);
    var packet = mock(PacketFakeplayerManager.class);
    var tabTeam = mock(FakeplayerTabTeamManager.class);
    when(main.getEconomyService()).thenReturn(economy);
    when(main.getPacketFakeplayerManager()).thenReturn(packet);
    when(main.getTabTeamManager()).thenReturn(tabTeam);

    var injector = mock(Injector.class);
    var scriptConfig = mock(ScriptConfig.class);
    var tpsLimiter = mock(TpsAdaptiveLimitManager.class);
    var autoSchedule = mock(AutoScheduleManager.class);
    when(injector.getInstance(ScriptConfig.class)).thenReturn(scriptConfig);
    when(injector.getInstance(TpsAdaptiveLimitManager.class)).thenReturn(tpsLimiter);
    when(injector.getInstance(AutoScheduleManager.class)).thenReturn(autoSchedule);
    Field injectorField = Main.class.getDeclaredField("injector");
    injectorField.setAccessible(true);
    injectorField.set(main, injector);

    AtomicBoolean inGlobalTask = new AtomicBoolean(false);
    try (MockedStatic<Schedulers> schedulers = mockStatic(Schedulers.class)) {
      schedulers
          .when(() -> Schedulers.callGlobal(any(), any(java.util.concurrent.Callable.class)))
          .thenAnswer(
              inv -> {
                java.util.concurrent.Callable<?> c = inv.getArgument(1);
                inGlobalTask.set(true);
                try {
                  return CompletableFuture.completedFuture(c.call());
                } finally {
                  inGlobalTask.set(false);
                }
              });

      AtomicBoolean reloadInsideGlobal = new AtomicBoolean(false);
      org.mockito.Mockito.doAnswer(
              inv -> {
                reloadInsideGlobal.set(inGlobalTask.get());
                return null;
              })
          .when(config)
          .reload();
      var ex = new CapturingExchange("http://localhost/reload");
      playerHandler().handleReload(ex);
      assertEquals(200, ex.status, ex.bodyText());
      assertTrue(reloadInsideGlobal.get(), "config.reload() must run inside global scheduler");
    }

    verify(config).reload();
    verify(aiChatConfig).reload();
    verify(scriptConfig).reload();
    verify(economy).reload();
    verify(packet).reload();
    verify(pingSetter).restart();
    verify(tabTeam).rebuild();
    verify(tpsLimiter).reload();
    verify(autoSchedule).reload();
    verify(translator).reload();
  }

  @Test
  void killAllSetsHealthInsideEntityThreadTasks() throws Exception {
    when(config.isHttpAdminBatch()).thenReturn(true);
    var alive1 = mock(Player.class);
    var alive2 = mock(Player.class);
    var dead = mock(Player.class);
    when(dead.isDead()).thenReturn(true);
    when(manager.getAll()).thenReturn(List.of(alive1, alive2, dead));

    AtomicBoolean inEntityTask = new AtomicBoolean(false);
    org.mockito.stubbing.Answer<Void> checkThread =
        inv -> {
          assertTrue(inEntityTask.get(), "setHealth must run inside entity scheduler task");
          return null;
        };
    org.mockito.Mockito.doAnswer(checkThread).when(alive1).setHealth(0D);
    org.mockito.Mockito.doAnswer(checkThread).when(alive2).setHealth(0D);

    try (MockedStatic<Schedulers> schedulers = mockStatic(Schedulers.class)) {
      schedulers
          .when(
              () ->
                  Schedulers.entity(
                      any(), any(org.bukkit.entity.Entity.class), any(Runnable.class)))
          .thenAnswer(
              inv -> {
                Runnable r = inv.getArgument(2);
                inEntityTask.set(true);
                try {
                  r.run();
                } finally {
                  inEntityTask.set(false);
                }
                return mock(TaskHandle.class);
              });
      schedulers
          .when(() -> Schedulers.callGlobal(any(), any(java.util.concurrent.Callable.class)))
          .thenAnswer(
              inv -> {
                java.util.concurrent.Callable<?> c = inv.getArgument(1);
                return CompletableFuture.completedFuture(c.call());
              });

      var ex = new CapturingExchange("http://localhost/killall");
      playerHandler().handleKillAll(ex);
      assertEquals(200, ex.status, ex.bodyText());
      assertTrue(ex.bodyText().contains("\"count\":2"), ex.bodyText());
    }
    verify(alive1).setHealth(0D);
    verify(alive2).setHealth(0D);
    verify(dead, never()).setHealth(0D);
  }

  @Test
  void gotoChecksAndSetActionUseSingleEntityRoundTrip() throws Exception {
    when(config.isHttpAdminGoto()).thenReturn(true);
    when(config.isGotoUnreachableDig()).thenReturn(false);
    var fake = mock(Player.class);
    var world = mock(World.class);
    var border = mock(WorldBorder.class);
    when(border.isInside(any(Location.class))).thenReturn(true);
    when(world.getWorldBorder()).thenReturn(border);
    when(world.getMinHeight()).thenReturn(0);
    when(world.getMaxHeight()).thenReturn(256);
    when(fake.getWorld()).thenReturn(world);
    when(fake.getLocation()).thenReturn(new Location(world, 0, 64, 0));
    when(manager.get("Bot")).thenReturn(fake);

    try (MockedStatic<Schedulers> schedulers = mockStatic(Schedulers.class);
        MockedStatic<WalkUtils> walk = mockStatic(WalkUtils.class)) {
      stubInlineSchedulers(schedulers);
      walk.when(() -> WalkUtils.withinHeight(any(), eq(64D))).thenReturn(true);
      walk.when(() -> WalkUtils.findStandLocation(eq(fake), any()))
          .thenReturn(new Location(world, 10, 64, 10));
      var ex = new CapturingExchange("http://localhost/goto?name=Bot&x=10&y=64&z=10");
      actionHandler().handleGoto(ex);
      assertEquals(200, ex.status, ex.bodyText());
      verify(actionManager, times(1))
          .setAction(
              eq(fake),
              eq(ActionType.GOTO),
              any(io.github.hello09x.fakeplayer.api.spi.ActionSetting.class));
      schedulers.verify(
          () -> Schedulers.entity(any(), any(org.bukkit.entity.Entity.class), any(Runnable.class)),
          times(1));
    }
  }
}
