package io.github.hello09x.fakeplayer.core.platform;

import java.lang.reflect.InvocationTargetException;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.jetbrains.annotations.Nullable;

/** Calls the split login entry point used by older Folia releases. */
public final class FoliaPlayerPlacement {

  private static final Logger LOGGER = Logger.getLogger(FoliaPlayerPlacement.class.getName());
  private static final Set<String> PLACEMENT_METHOD_NAMES = Set.of("placeNewPlayer");
  private static final boolean FOLIA = detectFolia();

  private FoliaPlayerPlacement() {}

  public static boolean isFolia() {
    return FOLIA;
  }

  private static boolean detectFolia() {
    try {
      Class.forName(
          "io.papermc.paper.threadedregions.RegionizedServer",
          false,
          FoliaPlayerPlacement.class.getClassLoader());
      return true;
    } catch (ClassNotFoundException ignored) {
      return false;
    }
  }

  public static boolean place(
      Object playerList,
      Object connection,
      Object player,
      @Nullable Object cookie,
      @Nullable Object savedData,
      @Nullable Supplier<?> reporter,
      String name,
      Location location) {
    return FOLIA
        && placePrepared(
            playerList, connection, player, cookie, savedData, reporter, name, location);
  }

  static boolean placePrepared(
      Object playerList,
      Object connection,
      Object player,
      @Nullable Object cookie,
      @Nullable Object savedData,
      @Nullable Supplier<?> reporter,
      String name,
      Location location) {
    int prefix = cookie == null ? 2 : 3;
    for (var method : playerList.getClass().getMethods()) {
      if (!PLACEMENT_METHOD_NAMES.contains(method.getName())) {
        continue;
      }
      var types = method.getParameterTypes();
      int length = types.length;
      if ((length != prefix + 3 && length != prefix + 4)
          || method.getReturnType() != void.class
          || !types[0].isInstance(connection)
          || !types[1].isInstance(player)
          || (cookie != null && !types[2].isInstance(cookie))
          || types[length - 2] != String.class
          || types[length - 1] != Location.class) {
        continue;
      }

      int dataIndex = length - 3;
      var dataType = types[dataIndex];
      if (dataType != Optional.class
          && (dataType.isPrimitive() || (savedData != null && !dataType.isInstance(savedData)))) {
        continue;
      }

      var args = new Object[length];
      args[0] = connection;
      args[1] = player;
      if (cookie != null) {
        args[2] = cookie;
      }
      if (dataIndex > prefix) {
        if (reporter == null) {
          continue;
        }
        args[prefix] = reporter.get();
      }
      args[dataIndex] = dataType == Optional.class ? Optional.ofNullable(savedData) : savedData;
      args[length - 2] = name;
      args[length - 1] = location;
      try {
        method.invoke(playerList, args);
        return true;
      } catch (InvocationTargetException error) {
        LOGGER.log(Level.WARNING, "Folia player placement failed", error.getCause());
        if (error.getCause() instanceof RuntimeException runtime) {
          throw runtime;
        }
        if (error.getCause() instanceof Error cause) {
          throw cause;
        }
        throw new IllegalStateException("Folia player placement failed", error.getCause());
      } catch (ReflectiveOperationException error) {
        LOGGER.log(Level.WARNING, "Could not call Folia player placement", error);
        throw new IllegalStateException("Could not call Folia player placement", error);
      }
    }
    LOGGER.log(
        Level.WARNING,
        "No matching Folia player placement method found on {0}",
        playerList.getClass().getName());
    return false;
  }
}
