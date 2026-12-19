package io.github.hello09x.fakeplayer.core.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.core.entity.Fakeplayer;
import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class FakeplayerListTest {

  private static Fakeplayer mockFakeplayer(String name, String creatorName) {
    var uuid = UUID.randomUUID();
    var creator = mock(CommandSender.class);
    when(creator.getName()).thenReturn(creatorName);
    var player = mock(Player.class);
    var fakeplayer = mock(Fakeplayer.class);
    when(fakeplayer.getName()).thenReturn(name);
    when(fakeplayer.getUUID()).thenReturn(uuid);
    when(fakeplayer.getCreator()).thenReturn(creator);
    when(fakeplayer.getPlayer()).thenReturn(player);
    return fakeplayer;
  }

  @Test
  void lookupByNameIsCaseInsensitive() {
    var list = new FakeplayerList();
    var fake = mockFakeplayer("BotOne", "alice");

    assertTrue(list.add(fake));
    assertSame(fake, list.getByName("BotOne"));
    assertSame(fake, list.getByName("botone"));
    assertFalse(list.add(mockFakeplayer("botone", "alice")));
    assertEquals(1, list.getSize());
  }

  @Test
  void snapshotsAreCachedAndInvalidatedOnMutation() {
    var list = new FakeplayerList();
    var first = mockFakeplayer("BotA", "alice");
    var second = mockFakeplayer("BotB", "alice");

    assertTrue(list.add(first));
    var fakes = list.getAll();
    var players = list.getAllPlayers();
    assertSame(fakes, list.getAll());
    assertSame(players, list.getAllPlayers());
    assertEquals(1, fakes.size());
    assertEquals(1, list.getByCreator("alice").size());

    assertTrue(list.add(second));
    assertNotSame(fakes, list.getAll());
    assertEquals(2, list.getAll().size());
    assertNotSame(players, list.getAllPlayers());
    assertEquals(2, list.getAllPlayers().size());

    assertTrue(list.remove(first));
    assertNull(list.getByUUID(first.getUUID()));
    assertNull(list.getByName("bota"));
    assertEquals(1, list.getSize());
    assertEquals(1, list.getAll().size());
    assertEquals(1, list.getAllPlayers().size());
  }
}
