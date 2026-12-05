package io.github.hello09x.fakeplayer.core.util;

import io.github.hello09x.fakeplayer.core.Main;
import java.lang.reflect.Constructor;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.jetbrains.annotations.NotNull;

/**
 * 不经过 NMS 聊天签名链, 直接构造 Paper 的 {@code AsyncChatEvent} 并把渲染结果发给所有观众。
 *
 * <p>参考 FakePlayerPlus 的修法: 假人没有真实会话, 连续快速发言时 NMS 的聊天处理器会静默丢弃部分消息 (Vane 等聊天格式化插件下尤为明显)。这里仍然触发聊天事件,
 * 所以格式化/权限插件照常工作, 只是广播由我们自己完成。
 *
 * <p>所有 Paper 专属类型都用反射访问, 避免 Spigot 上加载本类时常量池解析失败。
 */
public final class FakeplayerChatBroadcaster {

  private static final String ASYNC_CHAT_EVENT = "io.papermc.paper.event.player.AsyncChatEvent";
  private static final String CHAT_RENDERER = "io.papermc.paper.chat.ChatRenderer";
  private static final String SIGNED_MESSAGE = "net.kyori.adventure.chat.SignedMessage";
  private static final String PLAYER_CHAT_MESSAGE = "net.minecraft.network.chat.PlayerChatMessage";

  private FakeplayerChatBroadcaster() {}

  /**
   * @return 是否成功广播; 失败时调用方应回退到原来的 NMS 路径
   */
  public static boolean broadcast(@NotNull Player fake, @NotNull String message) {
    try {
      var loader = FakeplayerChatBroadcaster.class.getClassLoader();
      var eventClass = Class.forName(ASYNC_CHAT_EVENT, true, loader);
      var rendererClass = Class.forName(CHAT_RENDERER, true, loader);
      var signedClass = Class.forName(SIGNED_MESSAGE, true, loader);

      var renderer = rendererClass.getMethod("defaultRenderer").invoke(null);
      var component = Component.text(message);

      Constructor<?> constructor =
          eventClass.getConstructor(
              boolean.class,
              Player.class,
              Set.class,
              rendererClass,
              Component.class,
              Component.class,
              signedClass);
      var event =
          (Event)
              constructor.newInstance(
                  true,
                  fake,
                  viewers(),
                  renderer,
                  component,
                  component,
                  signed(fake, message, loader));

      Bukkit.getAsyncScheduler()
          .runNow(
              Main.getInstance(),
              $ -> {
                try {
                  if (!event.callEvent()
                      || (boolean) eventClass.getMethod("isCancelled").invoke(event)) {
                    return;
                  }
                  var finalRenderer = eventClass.getMethod("renderer").invoke(event);
                  var finalMessage = (Component) eventClass.getMethod("message").invoke(event);
                  var render =
                      rendererClass.getMethod(
                          "render", Player.class, Component.class, Component.class, Audience.class);
                  var displayName = fake.displayName();
                  for (var audience :
                      (Set<Audience>) eventClass.getMethod("viewers").invoke(event)) {
                    audience.sendMessage(
                        (Component)
                            render.invoke(
                                finalRenderer, fake, displayName, finalMessage, audience));
                  }
                } catch (Throwable t) {
                  Main.getInstance()
                      .getLogger()
                      .warning("Failed to broadcast fake player chat: " + t);
                }
              });
      return true;
    } catch (Throwable t) {
      Main.getInstance().getLogger().warning("Failed to create fake player chat event: " + t);
      return false;
    }
  }

  private static @NotNull Set<Audience> viewers() {
    var viewers = new HashSet<Audience>(Bukkit.getOnlinePlayers());
    viewers.add(Bukkit.getConsoleSender());
    return viewers;
  }

  private static Object signed(
      @NotNull Player fake, @NotNull String message, @NotNull ClassLoader loader)
      throws ReflectiveOperationException {
    try {
      var playerChatMessage = Class.forName(PLAYER_CHAT_MESSAGE, true, loader);
      var unsigned = playerChatMessage.getMethod("unsigned", UUID.class, String.class);
      var view = unsigned.invoke(null, fake.getUniqueId(), message);
      var adventureView = view.getClass().getMethod("adventureView");
      return adventureView.invoke(view);
    } catch (ReflectiveOperationException e) {
      return null;
    }
  }
}
