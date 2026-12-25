package io.github.hello09x.fakeplayer.core.compat.profile;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 原版 Spigot 的皮肤实现。
 *
 * <p>Spigot 缺少 Paper 的 {@code setPlayerProfile} 与带签名的 {@code ProfileProperty}, 因此:
 *
 * <ul>
 *   <li>档案读写统一用 Bukkit 的 {@link PlayerProfile} (两个平台都存在), 并通过反射调用 {@code getPlayerProfile()} 规避
 *       Paper/Spigot 的方法描述符差异 —— 直接用编译期签名会在 Spigot 上抛 {@code NoSuchMethodError};
 *   <li>补全用 Bukkit 自带的 {@link PlayerProfile#update()} (本身即异步拉取 Mojang 档案);
 *   <li>应用时通过反射把纹理写入目标的 NMS GameProfile: 用皮肤 URL 重建无签名的 textures 属性 (客户端仍会加载), 全程异常吞噬, 任何 NMS
 *       版本差异都不会导致假人生成失败。
 * </ul>
 */
public final class SpigotSkinCompat implements SkinCompat {

  private static final long NAME_CACHE_TTL_MS = 30_000L;

  // CraftPlayer 及其 NMS 类型在服务端运行期不变, 用 ClassValue 缓存反射句柄, 避免每次应用皮肤重扫方法表
  private static final ClassValue<Method> GET_PLAYER_PROFILE = classValueMethod("getPlayerProfile");

  private static final ClassValue<Method> GET_HANDLE = classValueMethod("getHandle");
  private static final ClassValue<Method> GET_GAME_PROFILE = classValueMethod("getGameProfile");
  private static final ClassValue<Method> GET_PROPERTIES = classValueMethod("getProperties");

  private static final ClassValue<Method> PUT_PROPERTY =
      new ClassValue<>() {
        @Override
        protected Method computeValue(Class<?> type) {
          try {
            for (var method : type.getMethods()) {
              if (method.getName().equals("put")
                  && method.getParameterCount() == 2
                  && method.getParameterTypes()[0] == String.class) {
                var p1 = method.getParameterTypes()[1];
                if (p1.getName().equals("com.mojang.authlib.properties.Property")
                    || p1.getSimpleName().equals("Property")) {
                  return method;
                }
              }
            }
            throw new IllegalStateException("put(String, Property) not found on " + type.getName());
          } catch (Throwable e) {
            throw new IllegalStateException(e);
          }
        }
      };

  private static volatile Constructor<?> propertyConstructor;

  private static ClassValue<Method> classValueMethod(String name) {
    return new ClassValue<>() {
      @Override
      protected Method computeValue(Class<?> type) {
        try {
          return type.getMethod(name);
        } catch (NoSuchMethodException e) {
          throw new IllegalStateException(e);
        }
      }
    };
  }

  private static Constructor<?> propertyConstructor() throws Exception {
    var cached = propertyConstructor;
    if (cached != null) {
      return cached;
    }
    var cls = Class.forName("com.mojang.authlib.properties.Property");
    var ctor = cls.getConstructor(String.class, String.class);
    propertyConstructor = ctor;
    return ctor;
  }

  private volatile Map<String, OfflinePlayer> nameCache = Map.of();
  private volatile long lastScan;

  private final com.google.common.cache.Cache<UUID, PlayerProfile> profileCache =
      com.google.common.cache.CacheBuilder.newBuilder()
          .expireAfterWrite(Duration.ofHours(1))
          .build();

  @Override
  public boolean hasTextures(@NotNull OfflinePlayer player) {
    var profile = getProfile(player);
    if (profile != null && hasSkin(profile)) {
      return true;
    }
    var cached = this.profileCache.getIfPresent(player.getUniqueId());
    return cached != null && hasSkin(cached);
  }

  @Override
  public @NotNull CompletableFuture<Boolean> completeAsync(@NotNull OfflinePlayer player) {
    var profile = getProfile(player);
    if (profile == null) {
      return CompletableFuture.completedFuture(false);
    }
    // Bukkit 的 update() 本身异步拉取 Mojang 档案并回填此 profile
    return profile
        .update()
        .handle(
            (updated, error) -> {
              if (error != null || updated == null) {
                return false;
              }
              var ok = hasSkin(updated);
              if (ok) {
                this.profileCache.put(player.getUniqueId(), updated);
              }
              return ok;
            });
  }

  @Override
  public @Nullable PlayerTextures getTextures(@NotNull OfflinePlayer player) {
    var profile = getProfile(player);
    if (profile != null && hasSkin(profile)) {
      return profile.getTextures();
    }
    var cached = this.profileCache.getIfPresent(player.getUniqueId());
    return cached != null && hasSkin(cached) ? cached.getTextures() : null;
  }

  @Override
  public boolean apply(@NotNull Player to, @NotNull OfflinePlayer from) {
    var profile = getProfile(from);
    if (profile == null || !hasSkin(profile)) {
      profile = this.profileCache.getIfPresent(from.getUniqueId());
    }
    if (profile == null || !hasSkin(profile)) {
      return false;
    }
    return applyToNms(to, profile.getTextures());
  }

  @Override
  public @Nullable OfflinePlayer findCached(@NotNull String name) {
    // Spigot 没有 getOfflinePlayerIfCached; getOfflinePlayers() 只读 usercache, 不写占位记录 (#169)
    // 全量扫描建索引, 30 秒内复用; 命中/未命中都缓存, 避免批量生成时反复遍历 usercache
    var key = name.toLowerCase(Locale.ROOT);
    var now = System.currentTimeMillis();
    if (now - this.lastScan < NAME_CACHE_TTL_MS) {
      return this.nameCache.get(key);
    }

    var index = new HashMap<String, OfflinePlayer>();
    for (var offline : Bukkit.getOfflinePlayers()) {
      var offlineName = offline.getName();
      if (offlineName != null) {
        index.putIfAbsent(offlineName.toLowerCase(Locale.ROOT), offline);
      }
    }
    this.nameCache = Map.copyOf(index);
    this.lastScan = now;
    return this.nameCache.get(key);
  }

  /** 反射调用 getPlayerProfile(), 编译期不绑定 Paper/Spigot 任一返回类型描述符。 */
  private static @Nullable PlayerProfile getProfile(@NotNull OfflinePlayer player) {
    try {
      var result = GET_PLAYER_PROFILE.get(player.getClass()).invoke(player);
      return result instanceof PlayerProfile profile ? profile : null;
    } catch (Throwable e) {
      return null;
    }
  }

  private static boolean hasSkin(@NotNull PlayerProfile profile) {
    var textures = profile.getTextures();
    return textures != null && !textures.isEmpty() && textures.getSkin() != null;
  }

  /**
   * 通过反射把纹理写入目标的 NMS GameProfile。
   *
   * <p>Spigot 没有 setPlayerProfile, 且 Bukkit PlayerTextures 只有 URL 没有签名, 因此用 URL 重建无签名的 textures 属性
   * (客户端仍会加载)。全程反射 + 异常吞噬, 任何版本差异都不会导致假人生成失败。
   */
  private static boolean applyToNms(@NotNull Player to, @NotNull PlayerTextures textures) {
    try {
      var value = toTextureValue(textures);

      // CraftPlayer#getHandle() -> ServerPlayer#getGameProfile()
      var serverPlayer = GET_HANDLE.get(to.getClass()).invoke(to);
      var gameProfile = GET_GAME_PROFILE.get(serverPlayer.getClass()).invoke(serverPlayer);

      // com.mojang.authlib.properties.Property(String, String)
      var property = propertyConstructor().newInstance("textures", value);

      // GameProfile#getProperties() -> PropertyMap#put(String, Property)
      var propertyMap = GET_PROPERTIES.get(gameProfile.getClass()).invoke(gameProfile);
      var put = PUT_PROPERTY.get(propertyMap.getClass());
      put.invoke(propertyMap, "textures", property);
      return true;
    } catch (Throwable e) {
      Bukkit.getLogger().warning("Spigot 应用皮肤失败(已降级): " + e);
      return false;
    }
  }

  private static @NotNull String toTextureValue(@NotNull PlayerTextures textures) {
    var json = new StringBuilder("{\"textures\":{");
    var skin = textures.getSkin();
    if (skin != null) {
      json.append("\"SKIN\":{\"url\":\"").append(skin.toExternalForm()).append("\"}");
    }
    var cape = textures.getCape();
    if (cape != null) {
      if (skin != null) {
        json.append(',');
      }
      json.append("\"CAPE\":{\"url\":\"").append(cape.toExternalForm()).append("\"}");
    }
    json.append("}}");
    return Base64.getEncoder().encodeToString(json.toString().getBytes(StandardCharsets.UTF_8));
  }
}
