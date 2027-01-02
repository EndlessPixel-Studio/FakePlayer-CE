package io.github.endlesspixel.fakeplayer.core.http;

import io.github.endlesspixel.fakeplayer.core.aichat.AiChatConfig;
import io.github.endlesspixel.fakeplayer.core.aichat.AiChatManager;
import io.github.hello09x.devtools.core.translation.PluginTranslator;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.ActionType;
import io.github.hello09x.fakeplayer.api.spi.NMSBridge;
import io.github.hello09x.fakeplayer.core.config.FakeplayerConfig;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerList;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerManager;
import io.github.hello09x.fakeplayer.core.manager.FakeplayerPingSetter;
import io.github.hello09x.fakeplayer.core.manager.action.ActionManager;
import io.github.hello09x.fakeplayer.core.platform.Platforms;
import io.github.hello09x.fakeplayer.core.script.ScriptManager;
import io.github.hello09x.fakeplayer.core.script.ScriptParser;
import io.github.hello09x.fakeplayer.core.util.GotoEscapeUtils;
import io.github.hello09x.fakeplayer.core.util.LookUtils;
import io.github.hello09x.fakeplayer.core.util.Schedulers;
import io.github.hello09x.fakeplayer.core.util.WalkUtils;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** 假人动作控制类 HTTP handler。 */
final class HttpActionHandler extends HttpSupport {

  private static final java.util.List<String> LOOK_DIRECTIONS =
      java.util.List.of("NORTH", "SOUTH", "EAST", "WEST", "UP", "DOWN");

  private static final double MAX_GOTO_DISTANCE = 1024;

  private final ScriptManager scriptManager;

  HttpActionHandler(
      FakeplayerManager manager,
      FakeplayerConfig config,
      ActionManager actionManager,
      NMSBridge bridge,
      FakeplayerList playerList,
      FakeplayerPingSetter pingSetter,
      PluginTranslator translator,
      AiChatManager aiChatManager,
      AiChatConfig aiChatConfig,
      ScriptManager scriptManager) {
    super(
        manager,
        config,
        actionManager,
        bridge,
        playerList,
        pingSetter,
        translator,
        aiChatManager,
        aiChatConfig);
    this.scriptManager = scriptManager;
  }

  public void handleSay(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminSay())) {
      return;
    }
    var name = query(ex, "name");
    if (name == null || name.isBlank()) {
      sendJson(ex, 400, "failure", "Name is required");
      return;
    }
    var message = query(ex, "message");
    if (message == null || message.isBlank()) {
      sendJson(ex, 400, "failure", "Message is required");
      return;
    }
    if (rejectBlocked(ex, name)) {
      return;
    }
    var fake = manager.get(name);
    if (fake == null) {
      sendJson(ex, 400, "failure", "The dummy does not exist.");
      return;
    }
    if (rejectBlocked(ex, fake.getName())) {
      return;
    }
    try {
      callOnEntity(
          fake,
          () -> {
            var setting = ActionSetting.once().clone();
            setting.message = message;
            actionManager.setAction(fake, ActionType.SAY, setting);
            return null;
          });
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  /** 让假人用 AI 说一句; {@code continuous=true} 时持续发言直到 /aichat/stop */
  public void handleAiChat(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminAichat())) {
      return;
    }
    if (!aiChatConfig.isEnabled()) {
      sendJson(ex, 403, "failure", "AI chat is disabled, enable it in ai-chat.yml");
      return;
    }
    var activeModel = aiChatConfig.resolveActiveModel();
    if (activeModel == null || activeModel.resolveApiKey() == null) {
      sendJson(ex, 403, "failure", "No API key configured in ai-chat.yml");
      return;
    }

    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }

    var mode =
        Optional.ofNullable(query(ex, "mode")).orElse("public").trim().toLowerCase(Locale.ROOT);
    Player target = null;
    if (mode.equals("private")) {
      var targetName = query(ex, "target");
      if (targetName == null || targetName.isBlank()) {
        sendJson(ex, 400, "failure", "Target is required for private mode");
        return;
      }
      target = Bukkit.getPlayerExact(targetName);
      if (target == null) {
        sendJson(ex, 400, "failure", "The target player is not online.");
        return;
      }
    } else if (!mode.equals("public")) {
      sendJson(ex, 400, "failure", "Unknown mode: " + mode);
      return;
    }

    final Integer interval;
    try {
      interval = intQuery(ex, "interval");
    } catch (IllegalArgumentException e) {
      sendJson(ex, 400, "failure", e.getMessage());
      return;
    }

    var continuous =
        Boolean.parseBoolean(Optional.ofNullable(query(ex, "continuous")).orElse("false"));
    if (continuous && !aiChatConfig.isAllowContinuous()) {
      sendJson(ex, 403, "failure", "Continuous AI chat is disabled in ai-chat.yml");
      return;
    }
    var chatTarget = target;
    try {
      callOnEntity(
          fake,
          () -> {
            if (continuous) {
              aiChatManager.start(fake, chatTarget, interval);
            } else {
              aiChatManager.say(fake, chatTarget);
            }
            return null;
          });
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleAiChatStop(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminAichat())) {
      return;
    }
    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }
    try {
      var stopped = callOnEntity(fake, () -> aiChatManager.stop(fake));
      var payload = new LinkedHashMap<String, Object>();
      payload.put("status", "success");
      payload.put("stopped", stopped);
      sendJson(ex, 200, payload);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleAction(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminAction())) {
      return;
    }
    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }

    var rawAction = query(ex, "action");
    if (rawAction == null || rawAction.isBlank()) {
      sendJson(ex, 400, "failure", "Action is required, available actions: " + actionNames());
      return;
    }
    final ActionType action;
    try {
      action = ActionType.valueOf(rawAction.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
    } catch (IllegalArgumentException e) {
      sendJson(
          ex,
          400,
          "failure",
          "Unknown action: " + rawAction + ", available actions: " + actionNames());
      return;
    }

    final Integer count;
    final Integer interval;
    final Integer wait;
    try {
      count = intQuery(ex, "count");
      interval = intQuery(ex, "interval");
      wait = intQuery(ex, "wait");
    } catch (IllegalArgumentException e) {
      sendJson(ex, 400, "failure", e.getMessage());
      return;
    }
    if (count != null && count < -1) {
      sendJson(ex, 400, "failure", "count must be -1 (unlimited) or greater than or equal to 0");
      return;
    }
    if (interval != null && interval < 0) {
      sendJson(ex, 400, "failure", "interval must be greater than or equal to 0");
      return;
    }
    if (wait != null && wait < 0) {
      sendJson(ex, 400, "failure", "wait must be greater than or equal to 0");
      return;
    }

    // 未指定 count 时: 指定了 interval 视为持续执行, 否则只执行一次
    final int maximum = count != null ? count : (interval != null && interval > 0 ? -1 : 1);
    final int tickInterval = interval == null ? 0 : interval;
    final int waitTicks = wait == null ? 0 : wait;
    final var message = query(ex, "message");
    if (action == ActionType.SAY && (message == null || message.isBlank())) {
      sendJson(ex, 400, "failure", "Message is required for the say action");
      return;
    }

    try {
      callOnEntity(
          fake,
          () -> {
            actionManager.setAction(
                fake, action, new ActionSetting(maximum, tickInterval, waitTicks, message));
            return null;
          });
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleStop(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminStop())) {
      return;
    }
    withTarget(ex, actionManager::stop);
  }

  public void handleTeleport(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminTeleport())) {
      return;
    }
    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }

    final Double x;
    final Double y;
    final Double z;
    final Double yaw;
    final Double pitch;
    try {
      x = doubleQuery(ex, "x");
      y = doubleQuery(ex, "y");
      z = doubleQuery(ex, "z");
      yaw = doubleQuery(ex, "yaw");
      pitch = doubleQuery(ex, "pitch");
    } catch (IllegalArgumentException e) {
      sendJson(ex, 400, "failure", e.getMessage());
      return;
    }

    World world = null;
    var worldName = query(ex, "world");
    if (worldName != null && !worldName.isBlank()) {
      world = Bukkit.getWorld(worldName);
      if (world == null) {
        sendJson(ex, 400, "failure", "Unknown world: " + worldName);
        return;
      }
    }
    final World targetWorld = world;

    try {
      if (Platforms.current().isPaper()) {
        var future =
            callOnEntity(
                fake,
                () -> {
                  var current = fake.getLocation();
                  var target =
                      new Location(
                          targetWorld == null ? current.getWorld() : targetWorld,
                          x == null ? current.getX() : x,
                          y == null ? current.getY() : y,
                          z == null ? current.getZ() : z,
                          yaw == null ? current.getYaw() : yaw.floatValue(),
                          pitch == null ? current.getPitch() : pitch.floatValue());
                  return fake.teleportAsync(target);
                });
        if (!Boolean.TRUE.equals(
            future.get(Schedulers.AWAIT_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS))) {
          sendJson(ex, 500, "failure", "Teleport failed or was cancelled");
          return;
        }
      } else {
        var ok =
            callOnEntity(
                fake,
                () -> {
                  var current = fake.getLocation();
                  var target =
                      new Location(
                          targetWorld == null ? current.getWorld() : targetWorld,
                          x == null ? current.getX() : x,
                          y == null ? current.getY() : y,
                          z == null ? current.getZ() : z,
                          yaw == null ? current.getYaw() : yaw.floatValue(),
                          pitch == null ? current.getPitch() : pitch.floatValue());
                  return fake.teleport(target);
                });
        if (!Boolean.TRUE.equals(ok)) {
          sendJson(ex, 500, "failure", "Teleport failed or was cancelled");
          return;
        }
      }
      sendJson(ex, 200, "success", null);
    } catch (TimeoutException e) {
      // 跨世界等慢传送可能仍在后台完成，超时不代表必然失败
      sendJson(ex, 504, "failure", "Teleport timed out; it may still complete in the background");
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleLook(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminLook())) {
      return;
    }
    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }

    String direction = null;
    var rawDirection = query(ex, "direction");
    if (rawDirection != null && !rawDirection.isBlank()) {
      direction = rawDirection.trim().toUpperCase(Locale.ROOT);
      if (!LOOK_DIRECTIONS.contains(direction)) {
        sendJson(
            ex,
            400,
            "failure",
            "Unknown direction: "
                + rawDirection
                + ", available directions: "
                + String.join(", ", LOOK_DIRECTIONS));
        return;
      }
    }

    double[] at = null;
    var rawAt = query(ex, "at");
    if (rawAt != null && !rawAt.isBlank()) {
      var parts = rawAt.split(",");
      if (parts.length != 3) {
        sendJson(ex, 400, "failure", "at must be in the form x,y,z");
        return;
      }
      at = new double[3];
      try {
        for (int i = 0; i < 3; i++) {
          at[i] = Double.parseDouble(parts[i].trim());
          // NaN/Infinity 同样能被 parseDouble 接受, 传进 LookUtils 会把 yaw/pitch 算坏
          if (!Double.isFinite(at[i])) {
            throw new NumberFormatException("non-finite coordinate");
          }
        }
      } catch (NumberFormatException e) {
        sendJson(ex, 400, "failure", "at must be in the form x,y,z");
        return;
      }
    }

    final Double yaw;
    final Double pitch;
    try {
      yaw = doubleQuery(ex, "yaw");
      pitch = doubleQuery(ex, "pitch");
    } catch (IllegalArgumentException e) {
      sendJson(ex, 400, "failure", e.getMessage());
      return;
    }
    if (direction == null && at == null && yaw == null && pitch == null) {
      sendJson(ex, 400, "failure", "One of direction, at, yaw or pitch is required");
      return;
    }

    final String targetDirection = direction;
    final double[] targetAt = at;
    try {
      callOnEntity(
          fake,
          () -> {
            var handle = bridge.fromPlayer(fake);
            if (targetDirection != null) {
              switch (targetDirection) {
                case "NORTH" -> setRotation(handle, 180, 0);
                case "SOUTH" -> setRotation(handle, 0, 0);
                case "EAST" -> setRotation(handle, -90, 0);
                case "WEST" -> setRotation(handle, 90, 0);
                case "UP" -> setRotation(handle, fake.getLocation().getYaw(), -90);
                case "DOWN" -> setRotation(handle, fake.getLocation().getYaw(), 90);
                default -> {}
              }
            } else if (targetAt != null) {
              LookUtils.lookAt(handle, new Location(null, targetAt[0], targetAt[1], targetAt[2]));
            } else {
              var current = fake.getLocation();
              setRotation(
                  handle,
                  yaw == null ? current.getYaw() : yaw.floatValue(),
                  pitch == null ? current.getPitch() : pitch.floatValue());
            }
            return null;
          });
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleHold(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminHold())) {
      return;
    }
    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }
    var rawSlot = query(ex, "slot");
    if (rawSlot == null || rawSlot.isBlank()) {
      sendJson(ex, 400, "failure", "Slot is required");
      return;
    }
    final int slot;
    try {
      slot = Integer.parseInt(rawSlot.trim());
    } catch (NumberFormatException e) {
      sendJson(ex, 400, "failure", "Invalid number: slot");
      return;
    }
    if (slot < 1 || slot > 9) {
      sendJson(ex, 400, "failure", "Slot must be between 1 and 9");
      return;
    }
    try {
      callOnEntity(
          fake,
          () -> {
            fake.getInventory().setHeldItemSlot(slot - 1);
            return null;
          });
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleSwap(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminSwap())) {
      return;
    }
    withTarget(
        ex,
        fake -> {
          bridge.fromPlayer(fake).swapItemWithOffhand();
        });
  }

  public void handleGoto(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminGoto())) {
      return;
    }
    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }

    final Double x;
    final Double y;
    final Double z;
    try {
      x = doubleQuery(ex, "x");
      y = doubleQuery(ex, "y");
      z = doubleQuery(ex, "z");
    } catch (IllegalArgumentException e) {
      sendJson(ex, 400, "failure", e.getMessage());
      return;
    }
    if (x == null || y == null || z == null) {
      sendJson(ex, 400, "failure", "x, y and z are required");
      return;
    }

    final String worldName = query(ex, "world");
    // 世界边界/距离等读取也必须在实体线程; 与 setAction 合并为单次实体任务, 减少一半阻塞往返
    final String error;
    try {
      error =
          callOnEntity(
              fake,
              () -> {
                var world = fake.getWorld();
                if (world == null) {
                  return "This location is unreachable";
                }
                if (worldName != null && !worldName.isBlank()) {
                  var requested = Bukkit.getWorld(worldName);
                  if (requested == null) {
                    return "Unknown world: " + worldName;
                  }
                  if (requested != world) {
                    return "The fake player cannot walk to another world";
                  }
                }
                var target = new Location(world, x, y, z);
                if (!WalkUtils.withinHeight(world, y)) {
                  return "Target is outside the world height range";
                }
                if (!world.getWorldBorder().isInside(target)) {
                  return "This location is unreachable";
                }
                if (target.distance(fake.getLocation()) > MAX_GOTO_DISTANCE) {
                  return "Target is too far away (max " + (int) MAX_GOTO_DISTANCE + " blocks)";
                }
                var found = WalkUtils.findStandLocation(fake, target.getBlock());
                if (found == null && config.isGotoUnreachableDig()) {
                  if (!GotoEscapeUtils.tryDigForStand(fake, target.getBlock())) {
                    return "This location is unreachable (no safe footing nearby)";
                  }
                  found = WalkUtils.findStandLocation(fake, target.getBlock());
                }
                if (found == null) {
                  return "This location is unreachable (no safe footing nearby)";
                }
                var setting = ActionSetting.continuous();
                setting.targetX = found.getX();
                setting.targetY = found.getY();
                setting.targetZ = found.getZ();
                setting.gotoAllowTeleport = config.isGotoUnstuckTeleport();
                setting.gotoAllowDig = config.isGotoUnstuckDig();
                setting.gotoAllowUnreachableDig = config.isGotoUnreachableDig();
                actionManager.setAction(fake, ActionType.GOTO, setting);
                return null;
              });
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
      return;
    }
    if (error != null) {
      sendJson(ex, 400, "failure", error);
      return;
    }
    sendJson(ex, 200, "success", null);
  }

  public void handleSetPing(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminSetPing())) {
      return;
    }
    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }
    final Integer ping;
    try {
      ping = intQuery(ex, "ping");
    } catch (IllegalArgumentException e) {
      sendJson(ex, 400, "failure", e.getMessage());
      return;
    }
    if (ping == null || ping < 0) {
      sendJson(ex, 400, "failure", "ping must be greater than or equal to 0");
      return;
    }
    var target = playerList.getByUUID(fake.getUniqueId());
    if (target == null) {
      sendJson(ex, 400, "failure", "The dummy does not exist.");
      return;
    }
    try {
      callOnEntity(
          fake,
          () -> {
            target.setPing(ping);
            return null;
          });
    } catch (Exception e) {
      sendJson(ex, 500, "failure", e.getMessage());
      return;
    }
    sendJson(ex, 200, "success", null);
  }

  public void handleSneak(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminSneak())) {
      return;
    }
    setSneakOrSprint(ex, query(ex, "name"), true);
  }

  public void handleSprint(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminSprint())) {
      return;
    }
    setSneakOrSprint(ex, query(ex, "name"), false);
  }

  private void setSneakOrSprint(Exchange ex, String name, boolean sneak) throws IOException {
    var fake = requireFake(ex, name);
    if (fake == null) {
      return;
    }
    var rawState = query(ex, "state");
    final boolean state;
    if (rawState == null || rawState.isBlank()) {
      state = sneak ? !fake.isSneaking() : !fake.isSprinting();
    } else if (rawState.trim().equalsIgnoreCase("true")) {
      state = true;
    } else if (rawState.trim().equalsIgnoreCase("false")) {
      state = false;
    } else {
      sendJson(ex, 400, "failure", "state must be true or false");
      return;
    }
    try {
      callOnEntity(
          fake,
          () -> {
            if (sneak) {
              fake.setSneaking(state);
            } else {
              fake.setSprinting(state);
            }
            return null;
          });
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleCmd(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminCmd())) {
      return;
    }
    var fake = requireFake(ex);
    if (fake == null) {
      return;
    }
    var command = query(ex, "command");
    if (command == null || command.isBlank()) {
      sendJson(ex, 400, "failure", "Command is required");
      return;
    }
    try {
      callOnEntity(
          fake,
          () -> {
            manager.issueCommands(fake, List.of(command));
            return null;
          });
      sendJson(ex, 200, "success", null);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleScriptList(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminScript())) {
      return;
    }
    try {
      var scripts = scriptManager.listScripts();
      var payload = new LinkedHashMap<String, Object>();
      payload.put("status", "success");
      payload.put("count", scripts.size());
      payload.put("scripts", scripts);
      sendJson(ex, 200, payload);
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  public void handleScriptRun(Exchange ex) throws IOException {
    if (!preflight(ex, config.isHttpAdminScript())) {
      return;
    }
    var name = query(ex, "name");
    if (name == null || name.isBlank()) {
      sendJson(ex, 400, "failure", "Name is required");
      return;
    }
    try {
      var result = callSync(() -> scriptManager.run(Bukkit.getConsoleSender(), name, false));
      switch (result.status()) {
        case NOT_FOUND -> sendJson(ex, 404, "failure", "Script does not exist: " + name.trim());
        case IO_ERROR ->
            sendJson(
                ex,
                500,
                "failure",
                "Failed to read script: "
                    + (result.message() == null ? "unknown error" : result.message()));
        case PARSE_ERROR -> sendJson(ex, 400, "failure", parseErrorMessage(result.parseError()));
        case BUSY -> sendJson(ex, 409, "failure", "Script is already running");
        case STARTED -> {
          var payload = new LinkedHashMap<String, Object>();
          payload.put("status", "success");
          payload.put("name", result.name());
          payload.put("started", true);
          sendJson(ex, 200, payload);
        }
      }
    } catch (Exception e) {
      sendJson(ex, 500, "failure", rootMsg(e));
    }
  }

  private static String parseErrorMessage(ScriptParser.ScriptParseException e) {
    if (e == null) {
      return "Invalid script";
    }
    return switch (e.type()) {
      case INVALID_SLEEP -> "Invalid sleep at line " + e.lineNumber() + ": " + e.argument();
      case COMMAND_DISABLED -> "Command disabled at line " + e.lineNumber() + ": " + e.argument();
      case NOT_MCFUNCTION ->
          "Not an mcfunction file at line " + e.lineNumber() + ": " + e.argument();
    };
  }
}
