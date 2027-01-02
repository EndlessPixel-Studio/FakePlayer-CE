package io.github.hello09x.fakeplayer.core.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class AttributesMovementSpeedTest {

  @Test
  void validMovementSpeedIsUntouched() {
    var player = mock(Player.class);
    var instance = mock(AttributeInstance.class);
    when(player.getAttribute(Attributes.movementSpeed())).thenReturn(instance);
    when(instance.getValue()).thenReturn(0.1D);

    assertFalse(Attributes.sanitizeMovementSpeed(player, null));

    verify(instance, never()).setBaseValue(0.1D);
    verify(instance, never()).getModifiers();
  }

  @Test
  void zeroSpeedRestoresDefaultBaseValue() {
    var player = mock(Player.class);
    var instance = mock(AttributeInstance.class);
    when(player.getName()).thenReturn("Bot");
    when(player.getAttribute(Attributes.movementSpeed())).thenReturn(instance);
    when(instance.getValue()).thenReturn(0.0D, 0.1D);
    when(instance.getDefaultValue()).thenReturn(0.1D);

    var logs = new ArrayList<LogRecord>();
    var logger = recordingLogger(logs);

    assertTrue(Attributes.sanitizeMovementSpeed(player, logger));

    verify(instance).setBaseValue(0.1D);
    verify(instance, never()).getModifiers();
    assertTrue(logs.stream().anyMatch(r -> r.getMessage().contains("Bot")));
  }

  @Test
  void negativeSpeedWithBadModifierRemovesModifierAndRetries() {
    var player = mock(Player.class);
    var instance = mock(AttributeInstance.class);
    var modifier = mock(AttributeModifier.class);
    when(player.getAttribute(Attributes.movementSpeed())).thenReturn(instance);
    when(instance.getValue()).thenReturn(-0.5D, -0.2D, 0.1D);
    when(instance.getDefaultValue()).thenReturn(0.1D);
    when(instance.getModifiers()).thenReturn(List.of(modifier));

    assertTrue(Attributes.sanitizeMovementSpeed(player, null));

    verify(instance, times(2)).setBaseValue(0.1D);
    verify(instance).removeModifier(modifier);
  }

  @Test
  void nonFiniteSpeedIsRepaired() {
    for (double bad :
        new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
      var player = mock(Player.class);
      var instance = mock(AttributeInstance.class);
      when(player.getAttribute(Attributes.movementSpeed())).thenReturn(instance);
      when(instance.getValue()).thenReturn(bad, 0.1D);
      when(instance.getDefaultValue()).thenReturn(0.1D);

      assertTrue(Attributes.sanitizeMovementSpeed(player, null), "expected repair for " + bad);
      verify(instance).setBaseValue(0.1D);
    }
  }

  @Test
  void invalidAttributeDefaultFallsBackToVanillaValue() {
    var player = mock(Player.class);
    var instance = mock(AttributeInstance.class);
    when(player.getAttribute(Attributes.movementSpeed())).thenReturn(instance);
    when(instance.getValue()).thenReturn(0.0D, 0.1D);
    when(instance.getDefaultValue()).thenReturn(0.0D);

    assertTrue(Attributes.sanitizeMovementSpeed(player, null));

    verify(instance).setBaseValue(0.1D);
  }

  @Test
  void missingAttributeIsSafelyIgnored() {
    var player = mock(Player.class);
    when(player.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED)).thenReturn(null);

    assertFalse(Attributes.sanitizeMovementSpeed(player, null));
  }

  private static Logger recordingLogger(List<LogRecord> records) {
    var logger = Logger.getAnonymousLogger();
    logger.setUseParentHandlers(false);
    logger.addHandler(
        new Handler() {
          @Override
          public void publish(LogRecord record) {
            records.add(record);
          }

          @Override
          public void flush() {}

          @Override
          public void close() {}
        });
    return logger;
  }
}
