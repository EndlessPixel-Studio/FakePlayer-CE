package io.github.hello09x.fakeplayer.core.compat.profile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.bukkit.profile.PlayerTextures;
import org.junit.jupiter.api.Test;

class SpigotSkinCompatTest {

  private static String textureValue(URL skin, URL cape) throws Exception {
    var textures = mock(PlayerTextures.class);
    when(textures.getSkin()).thenReturn(skin);
    when(textures.getCape()).thenReturn(cape);
    Method method =
        SpigotSkinCompat.class.getDeclaredMethod("toTextureValue", PlayerTextures.class);
    method.setAccessible(true);
    var encoded = (String) method.invoke(null, textures);
    return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
  }

  @Test
  void encodesSkinOnly() throws Exception {
    var json = textureValue(new URL("https://textures.minecraft.net/texture/abc123"), null);
    assertEquals(
        "{\"textures\":{\"SKIN\":{\"url\":\"https://textures.minecraft.net/texture/abc123\"}}}",
        json);
  }

  @Test
  void encodesSkinAndCape() throws Exception {
    var json =
        textureValue(
            new URL("https://textures.minecraft.net/texture/skin"),
            new URL("https://textures.minecraft.net/texture/cape"));
    assertTrue(json.contains("\"SKIN\":{\"url\":\"https://textures.minecraft.net/texture/skin\"}"));
    assertTrue(json.contains("\"CAPE\":{\"url\":\"https://textures.minecraft.net/texture/cape\"}"));
  }

  @Test
  void encodesEmptyTextures() throws Exception {
    assertEquals("{\"textures\":{}}", textureValue(null, null));
  }
}
