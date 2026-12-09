package io.github.hello09x.fakeplayer.core.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.hello09x.fakeplayer.api.spi.NMSServerPlayer;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LookUtilsTest {

  private NMSServerPlayer handle;
  private Player bukkit;

  @BeforeEach
  void setUp() {
    handle = mock(NMSServerPlayer.class);
    bukkit = mock(Player.class);
    when(handle.getPlayer()).thenReturn(bukkit);
    // 眼睛在原点
    when(bukkit.getEyeLocation()).thenReturn(new Location(null, 0, 0, 0));
  }

  private float yawLookingAt(double x, double y, double z) {
    LookUtils.lookAt(handle, new Location(null, x, y, z));
    var captor = org.mockito.ArgumentCaptor.forClass(Float.class);
    org.mockito.Mockito.verify(handle, org.mockito.Mockito.atLeastOnce()).setYRot(captor.capture());
    return captor.getValue();
  }

  /** -180° 与 180° 是同一朝向, 断言时按 cos/sin 比较方向向量 */
  private static void assertSameDirection(float expectedYaw, float actualYaw) {
    var e = Math.toRadians(expectedYaw);
    var a = Math.toRadians(actualYaw);
    assertEquals(Math.cos(e), Math.cos(a), 0.01f, "yaw=" + actualYaw);
    assertEquals(Math.sin(e), Math.sin(a), 0.01f, "yaw=" + actualYaw);
  }

  @Test
  void facesSouthWhenTargetIsSouth() {
    // Minecraft: +Z = 南 = 0°
    assertSameDirection(0f, yawLookingAt(0, 0, 10));
  }

  @Test
  void facesNorthWhenTargetIsNorth() {
    // -Z = 北 = 180° (atan2 可能返回 -180°, 同一朝向)
    assertSameDirection(180f, yawLookingAt(0, 0, -10));
  }

  @Test
  void facesEastWhenTargetIsEast() {
    // +X = 东 = -90°
    assertSameDirection(-90f, yawLookingAt(10, 0, 0));
  }

  @Test
  void facesWestWhenTargetIsWest() {
    // -X = 西 = 90°
    assertSameDirection(90f, yawLookingAt(-10, 0, 0));
  }
}
