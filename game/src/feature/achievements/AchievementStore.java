package feature.achievements;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import engine.utils.JsonHandler;
import engine.utils.logging.DungeonLogger;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Loads achievement definitions and persists unlock state in a separate runtime JSON file. */
final class AchievementStore {

  private static final String KEY_ACHIEVEMENTS = "achievements";
  private static final String KEY_UNLOCKED = "unlocked";
  private static final DungeonLogger LOGGER = DungeonLogger.getLogger(AchievementStore.class);

  private final String definitionPath;
  private final Path statusPath;
  private final Map<String, Achievement> definitions = new LinkedHashMap<>();
  private final Set<String> unlockedAchievements = new LinkedHashSet<>();
  private boolean loaded;

  AchievementStore(String definitionPath, Path statusPath) {
    this.definitionPath = normalizeDefinitionPath(definitionPath);
    this.statusPath = normalizeStatusPath(statusPath);
  }

  boolean hasDefinitions() {
    ensureLoaded();
    return !definitions.isEmpty();
  }

  List<Achievement> achievementsForMenu() {
    ensureLoaded();
    return definitions.values().stream().toList();
  }

  Optional<Achievement> definition(String id) {
    ensureLoaded();
    return Optional.ofNullable(definitions.get(id));
  }

  boolean unlock(String id) {
    ensureLoaded();
    if (!definitions.containsKey(id) || unlockedAchievements.contains(id)) {
      return false;
    }
    unlockedAchievements.add(id);
    saveStatus();
    return true;
  }

  Optional<Achievement> platinumAchievement() {
    ensureLoaded();
    return definitions.values().stream().filter(Achievement::platinum).findFirst();
  }

  boolean allNonPlatinumAchievementsUnlocked() {
    ensureLoaded();
    return definitions.values().stream()
        .filter(achievement -> !achievement.platinum())
        .allMatch(achievement -> unlockedAchievements.contains(achievement.id()));
  }

  boolean isUnlocked(String id) {
    ensureLoaded();
    return unlockedAchievements.contains(id);
  }

  private void ensureLoaded() {
    if (loaded) {
      return;
    }
    try {
      loadDefinitions();
      loadStatus();
      loaded = true;
    } catch (RuntimeException e) {
      definitions.clear();
      unlockedAchievements.clear();
      throw e;
    }
  }

  private String normalizeDefinitionPath(String definitionPath) {
    if (definitionPath == null || definitionPath.isBlank()) {
      throw new IllegalArgumentException("achievement definition path must not be blank");
    }
    return definitionPath.trim();
  }

  private Path normalizeStatusPath(Path statusPath) {
    if (statusPath == null || statusPath.toString().isBlank()) {
      throw new IllegalArgumentException("achievement status path must not be blank");
    }
    return statusPath;
  }

  private void loadDefinitions() {
    readInternal(definitionPath)
        .ifPresent(
            json -> {
              Map<String, Object> root = JsonHandler.readJson(normalizeDefinitionJson(json));
              Object achievementsNode = root.get(KEY_ACHIEVEMENTS);
              if (!(achievementsNode instanceof List<?> achievements)) {
                throw new IllegalArgumentException(
                    definitionPath + " must contain an 'achievements' array");
              }
              for (Object node : achievements) {
                Achievement achievement = AchievementDefinitionParser.parseAchievement(node);
                definitions.put(achievement.id(), achievement);
              }
            });
  }

  private String normalizeDefinitionJson(String json) {
    String trimmed = json.trim();
    if (trimmed.startsWith("[")) {
      return "{\"" + KEY_ACHIEVEMENTS + "\":" + trimmed + "}";
    }
    return json;
  }

  private Optional<String> readInternal(String path) {
    if (Gdx.files == null) {
      return Optional.empty();
    }
    FileHandle file = Gdx.files.internal(path);
    if (!file.exists()) {
      return Optional.empty();
    }
    return Optional.of(file.readString(StandardCharsets.UTF_8.name()));
  }

  private void loadStatus() {
    if (!Files.exists(statusPath)) {
      return;
    }
    try {
      Map<String, Object> root =
          JsonHandler.readJson(Files.readString(statusPath, StandardCharsets.UTF_8));
      addStringList(root.get(KEY_UNLOCKED), unlockedAchievements);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read achievement status: " + statusPath, e);
    } catch (IllegalArgumentException e) {
      LOGGER.warn("Ignoring invalid achievement status '{}': {}", statusPath, e.getMessage());
    }
  }

  private void addStringList(Object node, Set<String> target) {
    if (!(node instanceof List<?> list)) {
      return;
    }
    list.stream().map(String::valueOf).filter(definitions::containsKey).forEach(target::add);
  }

  private void saveStatus() {
    Map<String, Object> root = new LinkedHashMap<>();
    root.put(KEY_UNLOCKED, sortedList(unlockedAchievements));

    try {
      Path parent = statusPath.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Files.writeString(statusPath, JsonHandler.writeJson(root, true), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not write achievement status: " + statusPath, e);
    }
  }

  private List<Object> sortedList(Set<String> values) {
    return values.stream().sorted().map(Object.class::cast).toList();
  }
}
