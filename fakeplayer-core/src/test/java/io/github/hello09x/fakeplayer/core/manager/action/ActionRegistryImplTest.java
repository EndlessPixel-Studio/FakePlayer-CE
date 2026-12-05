package io.github.hello09x.fakeplayer.core.manager.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import io.github.hello09x.fakeplayer.api.action.ActionFactory;
import io.github.hello09x.fakeplayer.api.spi.ActionTicker;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ActionRegistryImplTest {

  @Test
  void namesAreCaseInsensitiveAndDuplicatesRejected() {
    var registry = new ActionRegistryImpl();
    var factory = factory();

    assertTrue(registry.register("My-Action", "fakeplayer.action.custom", factory));
    assertFalse(registry.register("my_action", factory()));

    assertTrue(registry.contains("MY-ACTION"));
    assertTrue(registry.contains("my_action"));
    assertSame(factory, registry.get("MY_ACTION"));
    assertEquals("fakeplayer.action.custom", registry.getTranslationKey("my-action"));
    assertEquals(Set.of("My-Action"), registry.names());
  }

  @Test
  void invalidNamesAreRejected() {
    var registry = new ActionRegistryImpl();

    assertThrows(IllegalArgumentException.class, () -> registry.register("has space", factory()));
    assertThrows(IllegalArgumentException.class, () -> registry.register("", factory()));
  }

  private static ActionFactory factory() {
    return (fake, setting, bridge) -> mock(ActionTicker.class);
  }
}
