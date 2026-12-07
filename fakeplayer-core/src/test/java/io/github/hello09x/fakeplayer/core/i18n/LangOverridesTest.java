package io.github.hello09x.fakeplayer.core.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class LangOverridesTest {

  private static final List<String> BUILT_IN = List.of("en", "zh", "zh_cn", "zh_tw", "zh_hk", "ja");

  @Test
  void everyBuiltInCodeMapsToAnExistingResource() {
    var loader = LangOverridesTest.class.getClassLoader();
    for (var code : BUILT_IN) {
      var resource = LangOverrides.resourceName(code);
      assertNotNull(resource, "no resource mapping for " + code);
      assertNotNull(
          loader.getResource(resource),
          "resource mapped for " + code + " does not exist: " + resource);
    }
  }

  @Test
  void twAndHkMapToUppercaseResourceNames() {
    assertEquals("message/message_zh_TW.properties", LangOverrides.resourceName("zh_tw"));
    assertEquals("message/message_zh_HK.properties", LangOverrides.resourceName("zh_hk"));
  }

  @Test
  void zhCnIsAnAliasOfZh() {
    assertEquals(LangOverrides.resourceName("zh"), LangOverrides.resourceName("zh_cn"));
  }

  @Test
  void mappingIsCaseInsensitive() {
    assertEquals(LangOverrides.resourceName("zh_tw"), LangOverrides.resourceName("ZH_TW"));
    assertEquals(
        LangOverrides.resourceName("zh_hk"), LangOverrides.resourceName("Zh-Hk".replace('-', '_')));
  }

  @Test
  void unknownCodeHasNoResource() {
    assertNull(LangOverrides.resourceName("fr"));
  }
}
