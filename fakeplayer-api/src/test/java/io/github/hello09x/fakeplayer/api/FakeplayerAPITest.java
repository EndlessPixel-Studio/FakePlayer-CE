package io.github.hello09x.fakeplayer.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.hello09x.fakeplayer.api.action.ActionRegistry;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.profile.PlayerTextures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class FakeplayerAPITest {

  @AfterEach
  void tearDown() {
    // 门面持有静态状态, 每个用例结束后清理, 避免相互污染
    var current = FakeplayerAPI.get();
    if (current != null) {
      FakeplayerAPI.unregister(current);
    }
  }

  @Test
  void unavailableWhenNothingRegistered() {
    var leftover = FakeplayerAPI.get();
    if (leftover != null) {
      FakeplayerAPI.unregister(leftover);
    }
    assertFalse(FakeplayerAPI.isAvailable());
    assertNull(FakeplayerAPI.get());
  }

  @Test
  void registerMakesApiAvailable() {
    var api = new StubApi();
    FakeplayerAPI.register(api);

    assertTrue(FakeplayerAPI.isAvailable());
    assertSame(api, FakeplayerAPI.get());
  }

  @Test
  void reRegisterReplacesPreviousInstance() {
    var first = new StubApi();
    var second = new StubApi();
    FakeplayerAPI.register(first);
    FakeplayerAPI.register(second);

    assertSame(second, FakeplayerAPI.get());

    // 注销旧实例不应影响当前注册的新实例
    FakeplayerAPI.unregister(first);
    assertSame(second, FakeplayerAPI.get());
  }

  @Test
  void unregisterCurrentClearsApi() {
    var api = new StubApi();
    FakeplayerAPI.register(api);
    FakeplayerAPI.unregister(api);

    assertFalse(FakeplayerAPI.isAvailable());
    assertNull(FakeplayerAPI.get());
  }

  @Test
  void facadeDelegatesQueriesToRegisteredImplementation() {
    var api = new StubApi();
    var uuid = UUID.randomUUID();
    api.fakeByUuid = uuid;
    api.size = 3;
    FakeplayerAPI.register(api);

    var current = FakeplayerAPI.get();
    assertTrue(current.isFake(uuid));
    assertFalse(current.isFake(UUID.randomUUID()));
    assertEquals(3, current.size());
    assertTrue(current.getAll().isEmpty());
  }

  /** 仅用于测试门面, 不依赖 Bukkit 运行时。 */
  private static final class StubApi implements FakeplayerApi {

    private UUID fakeByUuid;
    private int size;

    @Override
    public boolean isFake(Player player) {
      return false;
    }

    @Override
    public boolean isFake(UUID uuid) {
      return uuid.equals(fakeByUuid);
    }

    @Override
    public Player get(String name) {
      return null;
    }

    @Override
    public Player get(UUID uuid) {
      return null;
    }

    @Override
    public List<Player> getAll() {
      return List.of();
    }

    @Override
    public CompletableFuture<PlayerTextures> getTextures(String name) {
      return CompletableFuture.completedFuture(null);
    }

    @Override
    public String getCreatorName(Player fake) {
      return null;
    }

    @Override
    public CommandSender getCreator(Player fake) {
      return null;
    }

    @Override
    public ActionRegistry getActionRegistry() {
      return null;
    }

    @Override
    public void executeAction(Player fake, String actionName, ActionSetting setting) {}

    @Override
    public int size() {
      return size;
    }
  }
}
