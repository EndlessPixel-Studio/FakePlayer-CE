package io.github.endlesspixel.fakeplayer.core.manager;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.endlesspixel.fakeplayer.proxy.protocol.ProxySyncProtocol;
import io.github.hello09x.fakeplayer.core.Main;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.packet.PacketFakeplayer;
import io.github.hello09x.fakeplayer.core.packet.PacketFakeplayerManager;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProxySyncManagerTest {

  private Object previousMain;
  private Main main;

  @BeforeEach
  void setUp() throws Exception {
    main = mock(Main.class);
    when(main.getLogger()).thenReturn(Logger.getLogger("ProxySyncManagerTest"));
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    previousMain = field.get(null);
    field.set(null, main);
  }

  @AfterEach
  void tearDown() throws Exception {
    Field field = Main.class.getDeclaredField("instance");
    field.setAccessible(true);
    field.set(null, previousMain);
  }

  @Test
  void reportDoesNotSubtractPacketOnlyFakesFromRealPlayerCount() throws Exception {
    var entityFakes = List.of(mock(Player.class), mock(Player.class));
    var reals = List.of(mock(Player.class), mock(Player.class), mock(Player.class));
    var online = new java.util.ArrayList<Player>();
    online.addAll(entityFakes);
    online.addAll(reals);

    var manager = mock(FakeplayerManager.class);
    when(manager.getSize()).thenReturn(entityFakes.size());
    for (var fake : entityFakes) {
      when(manager.isNotFake(fake)).thenReturn(false);
    }
    for (var real : reals) {
      when(manager.isNotFake(real)).thenReturn(true);
    }

    var packetManager = mock(PacketFakeplayerManager.class);
    when(packetManager.getAll()).thenReturn(Collections.<PacketFakeplayer>singletonList(null));
    when(main.getPacketFakeplayerManager()).thenReturn(packetManager);

    try (var bukkit = mockStatic(Bukkit.class)) {
      var server = mock(Server.class);
      when(server.getName()).thenReturn("lobby");
      bukkit.when(Bukkit::getServer).thenReturn(server);
      bukkit.when(Bukkit::getOnlinePlayers).thenReturn(online);

      var sync = new ProxySyncManager(mock(FakeplayerConfig.class), manager);
      var report = ProxySyncManager.class.getDeclaredMethod("report");
      report.setAccessible(true);
      assertDoesNotThrow(() -> report.invoke(sync));

      var payload = ArgumentCaptor.forClass(byte[].class);
      verify(reals.get(0), times(1))
          .sendPluginMessage(eq(main), eq(ProxySyncProtocol.CHANNEL), payload.capture());
      var decoded = ProxySyncProtocol.decodeReport(payload.getValue());
      assertEquals(new ProxySyncProtocol.Report("lobby", 3, 3), decoded);
    }
  }
}
