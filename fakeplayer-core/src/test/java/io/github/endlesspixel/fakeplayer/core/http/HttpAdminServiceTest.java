package io.github.endlesspixel.fakeplayer.core.http;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class HttpAdminServiceTest {

  @Test
  void warnsOnWildcardHostWithoutAllowlist() {
    assertTrue(HttpAdminService.isExposedWithoutAllowlist("0.0.0.0", List.of()));
    assertTrue(HttpAdminService.isExposedWithoutAllowlist("::", null));
    assertTrue(HttpAdminService.isExposedWithoutAllowlist(" ", List.of(" ")));
    assertTrue(HttpAdminService.isExposedWithoutAllowlist("*", List.of()));
  }

  @Test
  void doesNotWarnWhenBoundLocallyOrAllowlisted() {
    assertFalse(HttpAdminService.isExposedWithoutAllowlist("127.0.0.1", List.of()));
    assertFalse(HttpAdminService.isExposedWithoutAllowlist("localhost", null));
    assertFalse(
        HttpAdminService.isExposedWithoutAllowlist("0.0.0.0", List.of("panel.example.com")));
  }
}
