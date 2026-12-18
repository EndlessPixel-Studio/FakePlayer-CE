package io.github.hello09x.fakeplayer.core.entity.action.impl;

import io.github.hello09x.fakeplayer.api.spi.Action;
import io.github.hello09x.fakeplayer.api.spi.ActionSetting;
import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 持续跟随某个在线玩家。到达后保持待机，目标移动后继续。 */
public class FollowAction implements Action {

  private static final float STEP_HEIGHT = 1.25F;
  private static final float DEFAULT_STEP_HEIGHT = 0.6F;
  private static final double FOLLOW_DISTANCE = 2.5;
  private static final double SPRINT_DISTANCE = 8.0;
  private static final double TELEPORT_DISTANCE = 48.0;
  private static final double SPEED = 0.22;
  private static final double WATER_SPEED = 0.16;
  private static final double JUMP_VELOCITY = 0.42;

  private final @NotNull NMSServerPlayer nms;
  private final @NotNull Player player;
  private final @NotNull ActionSetting setting;
  private final @Nullable UUID targetId;

  private boolean teleporting;

  public FollowAction(
      @NotNull NMSServerPlayer nms, @NotNull Player player, @NotNull ActionSetting setting) {
    this.nms = nms;
    this.player = player;
    this.setting = setting;
    this.targetId = parseTarget(setting.message);
    var attribute = player.getAttribute(Attribute.GENERIC_STEP_HEIGHT);
    if (attribute != null && attribute.getBaseValue() < STEP_HEIGHT) {
      attribute.setBaseValue(STEP_HEIGHT);
    }
  }

  @Override
  public boolean tick() {
    var target = targetId == null ? null : Bukkit.getPlayer(targetId);
    if (target == null || !target.isOnline() || target.isDead()) {
      finish();
      return true;
    }

    var location = player.getLocation();
    var targetLocation = target.getLocation();
    var dx = targetLocation.getX() - location.getX();
    var dy = targetLocation.getY() - location.getY();
    var dz = targetLocation.getZ() - location.getZ();
    var horizontal = Math.sqrt(dx * dx + dz * dz);

    if (!target.getWorld().equals(location.getWorld()) || horizontal > TELEPORT_DISTANCE) {
      if (!teleporting) {
        teleporting = true;
        player.teleportAsync(targetLocation);
      }
      return false;
    }
    teleporting = false;

    lookAt(dx, dy, dz);
    if (horizontal <= FOLLOW_DISTANCE && Math.abs(dy) < 1.2) {
      nms.setJumping(false);
      nms.setDeltaMovement(new Vector(0, player.getVelocity().getY(), 0));
      player.setVelocity(new Vector(0, player.getVelocity().getY(), 0));
      player.setSprinting(false);
      return false;
    }

    player.setSprinting(horizontal > SPRINT_DISTANCE);
    var inWater = player.isInWater() || location.getBlock().isLiquid();
    var speed = inWater ? WATER_SPEED : SPEED;
    var vx = horizontal > 0.001 ? dx / horizontal * speed : 0;
    var vz = horizontal > 0.001 ? dz / horizontal * speed : 0;

    if (inWater) {
      nms.setJumping(false);
      var vy = dy > 0.5 ? 0.08 : dy < -0.5 ? -0.08 : Math.min(player.getVelocity().getY(), 0);
      move(vx, vy, vz);
      return false;
    }

    var stepX = horizontal > 0.001 ? dx / horizontal : 0;
    var stepZ = horizontal > 0.001 ? dz / horizontal : 0;
    var front = location.clone().add(stepX * 0.7, 0, stepZ * 0.7);
    var obstacle =
        front.getBlock().getType().isSolid()
            && front.clone().add(0, 1, 0).getBlock().getType().isAir();

    if (obstacle && nms.onGround()) {
      nms.jumpFromGround();
      nms.setJumping(true);
      move(vx, JUMP_VELOCITY, vz);
    } else {
      nms.setJumping(false);
      move(vx, player.getVelocity().getY(), vz);
    }
    return false;
  }

  private void lookAt(double dx, double dy, double dz) {
    if (dx * dx + dz * dz <= 0.0001) {
      return;
    }
    var yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
    var pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.sqrt(dx * dx + dz * dz)));
    player.setRotation(yaw, pitch);
  }

  private void move(double vx, double vy, double vz) {
    var vector = new Vector(vx, vy, vz);
    nms.setDeltaMovement(vector);
    player.setVelocity(vector);
  }

  private void finish() {
    setting.remains = 0;
    reset();
  }

  private void reset() {
    nms.setJumping(false);
    nms.setDeltaMovement(new Vector(0, 0, 0));
    player.setVelocity(new Vector(0, 0, 0));
    player.setSprinting(false);
    var attribute = player.getAttribute(Attribute.GENERIC_STEP_HEIGHT);
    if (attribute != null && attribute.getBaseValue() > DEFAULT_STEP_HEIGHT) {
      attribute.setBaseValue(DEFAULT_STEP_HEIGHT);
    }
  }

  @Override
  public void inactiveTick() {
    reset();
  }

  @Override
  public void stop() {
    reset();
  }

  private static @Nullable UUID parseTarget(@Nullable String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return UUID.fromString(raw.trim());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
