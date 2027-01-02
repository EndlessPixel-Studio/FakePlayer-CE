package io.github.hello09x.fakeplayer.core.script;

import java.time.Duration;
import java.time.ZoneId;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Parsed script trigger definition from {@code script.yml}. */
public record ScriptTrigger(
    @NotNull String name,
    @NotNull String script,
    @Nullable String cron,
    @Nullable Duration interval,
    @Nullable String event,
    @Nullable String world,
    @Nullable String fakeplayerPattern,
    @Nullable String creatorPattern,
    @Nullable String messageKeyword,
    @Nullable Double tpsBelow,
    @Nullable String scenePattern,
    @NotNull ZoneId timezone,
    @NotNull Duration cooldown,
    boolean allowOverlap,
    int maxConcurrent) {

  public boolean isScheduled() {
    return cron != null || interval != null;
  }

  public boolean isTpsEvent() {
    return "tps".equals(event);
  }
}
