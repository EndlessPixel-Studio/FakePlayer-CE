package io.github.hello09x.fakeplayer.core.manager.action;

import com.google.inject.Singleton;
import io.github.hello09x.fakeplayer.api.action.ActionFactory;
import io.github.hello09x.fakeplayer.api.action.ActionRegistry;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 动作注册表实现，名称统一按小写索引，对外保留原始名称。 */
@Singleton
public final class ActionRegistryImpl implements ActionRegistry {

  private final Map<String, Registered> actions = new ConcurrentHashMap<>();

  @Override
  public boolean register(@NotNull String name, @NotNull ActionFactory factory) {
    return this.register(name, null, factory);
  }

  @Override
  public boolean register(
      @NotNull String name, @Nullable String translationKey, @NotNull ActionFactory factory) {
    var key = normalize(name);
    if (key.isEmpty() || !name.matches("[A-Za-z0-9_-]+")) {
      throw new IllegalArgumentException("Invalid action name: " + name);
    }
    Objects.requireNonNull(factory, "factory");
    return this.actions.putIfAbsent(key, new Registered(name, translationKey, factory)) == null;
  }

  @Override
  public @Nullable ActionFactory get(@NotNull String name) {
    var entry = this.actions.get(normalize(name));
    return entry == null ? null : entry.factory();
  }

  @Override
  public @Nullable String getTranslationKey(@NotNull String name) {
    var entry = this.actions.get(normalize(name));
    return entry == null ? null : entry.translationKey();
  }

  @Override
  public @NotNull Set<String> names() {
    return Collections.unmodifiableSet(
        this.actions.values().stream()
            .map(Registered::name)
            .collect(java.util.stream.Collectors.toSet()));
  }

  @Override
  public boolean contains(@NotNull String name) {
    return this.actions.containsKey(normalize(name));
  }

  private static @NotNull String normalize(@NotNull String name) {
    return name.trim().toLowerCase(Locale.ROOT).replace('-', '_');
  }

  private record Registered(
      @NotNull String name, @Nullable String translationKey, @NotNull ActionFactory factory) {}
}
