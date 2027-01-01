package io.github.endlesspixel.fakeplayer.core.command.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SpawnJsonRequestTest {

  @Test
  void lifespanSecondsAcceptsPositiveInteger() {
    var request = SpawnJsonRequest.parse("{\"lifespan_seconds\": 30}");
    assertEquals(30L, request.lifespanSeconds());
  }

  @Test
  void lifespanSecondsRejectsFractionalValuesInsteadOfTruncatingToZero() {
    for (var raw :
        new String[] {
          "{\"lifespan_seconds\": 0.5}",
          "{\"lifespan_seconds\": 1.5}",
          "{\"lifespan_seconds\": 0}",
          "{\"lifespan_seconds\": -5}"
        }) {
      var error = assertThrows(SpawnJsonRequest.Invalid.class, () -> SpawnJsonRequest.parse(raw));
      assertEquals("fakeplayer.command.spawn.json.error.lifespan", error.key(), raw);
    }
  }

  @Test
  void rotationRejectsValuesThatOverflowFloat() {
    for (var raw : new String[] {"{\"yaw\": 1e39}", "{\"pitch\": -1e39}"}) {
      var error = assertThrows(SpawnJsonRequest.Invalid.class, () -> SpawnJsonRequest.parse(raw));
      assertEquals("fakeplayer.command.spawn.json.error.type", error.key(), raw);
      assertEquals("finite number", error.args()[1], raw);
    }
    var request = SpawnJsonRequest.parse("{\"yaw\": -90.5, \"pitch\": 45}");
    assertEquals(-90.5F, request.yaw());
    assertEquals(45F, request.pitch());
    var absent = SpawnJsonRequest.parse("{}");
    assertNull(absent.yaw());
    assertNull(absent.pitch());
  }

  @Test
  void lifespanSecondsRejectsValuesThatOverflowDurationToMillis() {
    var huge = "{\"lifespan_seconds\": " + Long.MAX_VALUE + "}";
    var error = assertThrows(SpawnJsonRequest.Invalid.class, () -> SpawnJsonRequest.parse(huge));
    assertEquals("fakeplayer.command.spawn.json.error.lifespan", error.key());
  }
}
