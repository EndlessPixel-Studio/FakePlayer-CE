package io.github.endlesspixel.fakeplayer.core.command.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
  void lifespanSecondsRejectsValuesThatOverflowDurationToMillis() {
    var huge = "{\"lifespan_seconds\": " + Long.MAX_VALUE + "}";
    var error = assertThrows(SpawnJsonRequest.Invalid.class, () -> SpawnJsonRequest.parse(huge));
    assertEquals("fakeplayer.command.spawn.json.error.lifespan", error.key());
  }
}
