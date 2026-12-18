package io.github.hello09x.fakeplayer.core.packet;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 反射构造 Mojang-mapped Tab 包，不引入 NMS 编译依赖。 */
public final class PacketOnlyPackets {

  private static final String GAME_PACKAGE = "net.minecraft.network.protocol.game.";
  private static final List<String> ACTIONS =
      List.of(
          "ADD_PLAYER",
          "UPDATE_LISTED",
          "UPDATE_GAME_MODE",
          "UPDATE_LATENCY",
          "UPDATE_DISPLAY_NAME",
          "UPDATE_LIST_ORDER",
          "UPDATE_HAT");

  private final Logger log;
  private final boolean supported;
  private final String unsupportedReason;
  private final Class<?> actionClass;
  private final Class<?> gameProfileClass;
  private final Class<?> gameTypeClass;
  private final Object survival;
  private final Constructor<?> updateConstructor;
  private final Constructor<?> entryConstructor;
  private final Constructor<?> removeConstructor;
  private final Constructor<?> profileConstructor;
  private final Field connectionField;
  private final Method sendMethod;

  public PacketOnlyPackets(@NotNull Logger log) {
    this.log = log;
    Class<?> actionClass = null;
    Class<?> gameProfileClass = null;
    Class<?> gameTypeClass = null;
    Object survival = null;
    Constructor<?> updateConstructor = null;
    Constructor<?> entryConstructor = null;
    Constructor<?> removeConstructor = null;
    Constructor<?> profileConstructor = null;
    Field connectionField = null;
    Method sendMethod = null;
    String reason = null;

    try {
      var updatePacketClass = Class.forName(GAME_PACKAGE + "ClientboundPlayerInfoUpdatePacket");
      actionClass = Class.forName(GAME_PACKAGE + "ClientboundPlayerInfoUpdatePacket$Action");
      var entryClass = Class.forName(GAME_PACKAGE + "ClientboundPlayerInfoUpdatePacket$Entry");
      var removePacketClass = Class.forName(GAME_PACKAGE + "ClientboundPlayerInfoRemovePacket");
      gameProfileClass = Class.forName("com.mojang.authlib.GameProfile");
      gameTypeClass = Class.forName("net.minecraft.world.level.GameType");

      updateConstructor = updatePacketClass.getConstructor(EnumSet.class, List.class);
      entryConstructor = findEntryConstructor(entryClass, gameProfileClass);
      removeConstructor = findRemoveConstructor(removePacketClass);
      profileConstructor = gameProfileClass.getConstructor(UUID.class, String.class);
      survival = gameTypeClass.getField("SURVIVAL").get(null);

      var serverPlayerClass = Class.forName("net.minecraft.server.level.ServerPlayer");
      connectionField = serverPlayerClass.getField("connection");
      var listenerClass =
          Class.forName("net.minecraft.server.network.ServerCommonPacketListenerImpl");
      sendMethod = findSendMethod(listenerClass, updatePacketClass);
      if (sendMethod == null) {
        throw new NoSuchMethodException("ServerCommonPacketListenerImpl#send(Packet)");
      }
    } catch (ReflectiveOperationException | RuntimeException e) {
      reason = e.getClass().getSimpleName() + ": " + e.getMessage();
      log.warning("Packet-only mode is unavailable: " + reason);
    }

    this.actionClass = actionClass;
    this.gameProfileClass = gameProfileClass;
    this.gameTypeClass = gameTypeClass;
    this.survival = survival;
    this.updateConstructor = updateConstructor;
    this.entryConstructor = entryConstructor;
    this.removeConstructor = removeConstructor;
    this.profileConstructor = profileConstructor;
    this.connectionField = connectionField;
    this.sendMethod = sendMethod;
    this.unsupportedReason = reason;
    this.supported = reason == null;
  }

  public boolean isSupported() {
    return supported;
  }

  public @NotNull String description() {
    return supported ? "mojmap tab packets" : "unavailable (" + unsupportedReason + ")";
  }

  public void show(@NotNull Collection<PacketFakeplayer> fakes) {
    if (!supported || fakes.isEmpty()) {
      return;
    }
    try {
      var entries = new ArrayList<Object>(fakes.size());
      for (var fake : fakes) {
        entries.add(createEntry(fake));
      }
      broadcast(updateConstructor.newInstance(actions(), entries));
    } catch (ReflectiveOperationException | RuntimeException e) {
      logFailure("show", e);
    }
  }

  public void show(@NotNull Collection<PacketFakeplayer> fakes, @NotNull Player viewer) {
    if (!supported || fakes.isEmpty()) {
      return;
    }
    try {
      var entries = new ArrayList<Object>(fakes.size());
      for (var fake : fakes) {
        entries.add(createEntry(fake));
      }
      send(viewer, updateConstructor.newInstance(actions(), entries));
    } catch (ReflectiveOperationException | RuntimeException e) {
      logFailure("show", e);
    }
  }

  public void remove(@NotNull Collection<UUID> ids) {
    if (!supported || ids.isEmpty()) {
      return;
    }
    try {
      broadcast(removeConstructor.newInstance(new ArrayList<>(ids)));
    } catch (ReflectiveOperationException | RuntimeException e) {
      logFailure("remove", e);
    }
  }

  private @NotNull Object createEntry(@NotNull PacketFakeplayer fake)
      throws ReflectiveOperationException {
    var profile = profileConstructor.newInstance(fake.uuid(), fake.name());
    var types = entryConstructor.getParameterTypes();
    var args = new Object[types.length];
    for (var i = 0; i < types.length; i++) {
      var type = types[i];
      if (type == UUID.class) {
        args[i] = fake.uuid();
      } else if (type == gameProfileClass) {
        args[i] = profile;
      } else if (type == boolean.class) {
        args[i] = i == 2;
      } else if (type == int.class) {
        args[i] = i == 3 ? fake.latency() : 0;
      } else if (type == gameTypeClass) {
        args[i] = survival;
      }
    }
    return entryConstructor.newInstance(args);
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  private @NotNull EnumSet<?> actions() {
    EnumSet set = EnumSet.noneOf((Class<? extends Enum>) actionClass);
    for (var name : ACTIONS) {
      try {
        set.add(Enum.valueOf((Class) actionClass, name));
      } catch (IllegalArgumentException ignored) {
        // 版本差异: 只启用该服务端实际存在的动作
      }
    }
    return set;
  }

  private void broadcast(@NotNull Object packet) {
    for (var viewer : Bukkit.getOnlinePlayers()) {
      try {
        send(viewer, packet);
      } catch (ReflectiveOperationException | RuntimeException e) {
        logFailure("send", e);
      }
    }
  }

  private void send(@NotNull Player viewer, @NotNull Object packet)
      throws ReflectiveOperationException {
    var handle = viewer.getClass().getMethod("getHandle").invoke(viewer);
    var connection = connectionField.get(handle);
    sendMethod.invoke(connection, packet);
  }

  private void logFailure(@NotNull String action, @NotNull Exception e) {
    log.warning(
        "Packet-only "
            + action
            + " failed: "
            + e.getClass().getSimpleName()
            + ": "
            + e.getMessage());
  }

  private static @NotNull Constructor<?> findEntryConstructor(
      @NotNull Class<?> entryClass, @NotNull Class<?> profileClass) throws NoSuchMethodException {
    for (var constructor : entryClass.getConstructors()) {
      var types = constructor.getParameterTypes();
      if (types.length >= 5 && types[0] == UUID.class && types[1] == profileClass) {
        return constructor;
      }
    }
    throw new NoSuchMethodException("PlayerInfoUpdatePacket$Entry(UUID, GameProfile, ...)");
  }

  private static @NotNull Constructor<?> findRemoveConstructor(@NotNull Class<?> packetClass)
      throws NoSuchMethodException {
    for (var constructor : packetClass.getConstructors()) {
      var types = constructor.getParameterTypes();
      if (types.length == 1 && types[0].isAssignableFrom(List.class)) {
        return constructor;
      }
    }
    throw new NoSuchMethodException("ClientboundPlayerInfoRemovePacket(List)");
  }

  private static @Nullable Method findSendMethod(
      @NotNull Class<?> listenerClass, @NotNull Class<?> packetClass) {
    for (var method : listenerClass.getMethods()) {
      if (method.getName().equals("send")
          && method.getParameterCount() == 1
          && method.getParameterTypes()[0].isAssignableFrom(packetClass)) {
        return method;
      }
    }
    return null;
  }
}
