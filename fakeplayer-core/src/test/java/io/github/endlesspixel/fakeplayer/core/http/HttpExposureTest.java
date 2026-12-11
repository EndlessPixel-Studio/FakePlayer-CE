package io.github.endlesspixel.fakeplayer.core.http;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class HttpExposureTest {

  @Test
  void warnsOnWildcardHostWithoutAllowlist() {
    assertTrue(HttpExposure.withoutAllowlist("0.0.0.0", List.of()));
    assertTrue(HttpExposure.withoutAllowlist("::", null));
    assertTrue(HttpExposure.withoutAllowlist(" ", List.of(" ")));
    assertTrue(HttpExposure.withoutAllowlist("*", List.of()));
  }

  @Test
  void doesNotWarnWhenBoundLocallyOrAllowlisted() {
    assertFalse(HttpExposure.withoutAllowlist("127.0.0.1", List.of()));
    assertFalse(HttpExposure.withoutAllowlist("localhost", null));
    assertFalse(HttpExposure.withoutAllowlist("0.0.0.0", List.of("panel.example.com")));
  }
}
