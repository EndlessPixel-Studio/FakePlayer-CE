package io.github.endlesspixel.fakeplayer.core.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.hello09x.fakeplayer.core.config.HttpApiKey;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HttpAdminAuthTest {

  private static final HttpApiKey PANEL_KEY =
      new HttpApiKey("panel", "panel-token", Set.of("list", "status", "info"));
  private static final HttpApiKey ADMIN_KEY = new HttpApiKey("admin", "admin-token", Set.of("*"));

  private final HttpAdminAuth auth =
      new HttpAdminAuth("legacy-token", List.of(PANEL_KEY, ADMIN_KEY));

  @Test
  void legacyTokenKeepsFullAccess() {
    var key = auth.authenticate("Bearer legacy-token");
    assertNotNull(key);
    assertEquals("token", key.name());
    assertTrue(key.allows("cmd"));
    assertTrue(key.allows("reload"));
    assertTrue(key.allows("anything"));
  }

  @Test
  void namedKeyOnlyAllowsListedEndpoints() {
    var key = auth.authenticate("Bearer panel-token");
    assertNotNull(key);
    assertEquals("panel", key.name());
    assertTrue(key.allows("status"));
    assertFalse(key.allows("cmd"));
    assertFalse(key.allows("spawn"));
  }

  @Test
  void wildcardKeyAllowsEveryEndpoint() {
    var key = auth.authenticate("Bearer admin-token");
    assertNotNull(key);
    assertTrue(key.allows("cmd"));
    assertTrue(key.allows("reload"));
  }

  @Test
  void rejectsMissingMalformedAndUnknownTokens() {
    assertNull(auth.authenticate(null));
    assertNull(auth.authenticate(""));
    assertNull(auth.authenticate("legacy-token"));
    assertNull(auth.authenticate("Basic legacy-token"));
    assertNull(auth.authenticate("Bearer "));
    assertNull(auth.authenticate("Bearer wrong-token"));
  }

  @Test
  void bearerSchemeIsCaseInsensitive() {
    var key = auth.authenticate("bearer panel-token");
    assertNotNull(key);
    assertEquals("panel", key.name());
  }

  @Test
  void apiKeyBlockedPlayersAreCaseInsensitiveAndOptional() {
    var key = new HttpApiKey("panel", "panel-token", Set.of("list"), Set.of(" Bot_Guard "));
    assertTrue(key.blocksPlayer("bot_guard"));
    assertTrue(key.blocksPlayer("BOT_GUARD"));
    assertFalse(key.blocksPlayer("Other"));
    assertFalse(PANEL_KEY.blocksPlayer("Bot_Guard"));
  }

  @Test
  void authenticateTokenMatchesNamedKeysAndLegacyToken() {
    assertEquals("panel", auth.authenticateToken("panel-token").name());
    assertEquals("admin", auth.authenticateToken("admin-token").name());
    assertEquals("token", auth.authenticateToken("legacy-token").name());
    assertNull(auth.authenticateToken(null));
    assertNull(auth.authenticateToken(""));
    assertNull(auth.authenticateToken("Bearer panel-token"));
    assertNull(auth.authenticateToken("wrong"));
  }

  @Test
  void blankLegacyTokenIsIgnored() {
    var onlyNamed = new HttpAdminAuth("", List.of(PANEL_KEY));
    assertNull(onlyNamed.authenticate("Bearer "));
    assertNotNull(onlyNamed.authenticate("Bearer panel-token"));
  }
}
