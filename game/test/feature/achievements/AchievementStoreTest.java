package feature.achievements;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.utils.JsonHandler;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Isolated("Reads achievement definitions through the global Gdx.files service")
class AchievementStoreTest {

  @Test
  void constructorStoresDefinitionPath() throws Exception {
    AchievementStore store =
        new AchievementStore(
            " custom/achievements.json ", Path.of("custom-achievement-unlock.json"));

    assertEquals("custom/achievements.json", definitionPath(store));
  }

  @Test
  void constructorStoresStatusPath() throws Exception {
    AchievementStore store =
        new AchievementStore("custom/achievements.json", Path.of("custom-achievement-unlock.json"));

    assertEquals(Path.of("custom-achievement-unlock.json"), statusPath(store));
  }

  @Test
  void constructorRejectsBlankDefinitionPath() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new AchievementStore(" ", Path.of("custom-achievement-unlock.json")));
  }

  @Test
  void constructorRejectsBlankStatusPath() {
    assertThrows(
        IllegalArgumentException.class,
        () -> new AchievementStore("achievement.json", Path.of("")));
  }

  @Test
  void parseAchievementIgnoresUnlockedFromDefinitionJson() {
    Map<String, Object> definition = validDefinition();
    definition.put("unlocked", true);

    AchievementDefinitionParser.parseAchievement(definition);

    assertFalse(
        Arrays.stream(Achievement.class.getRecordComponents())
            .anyMatch(component -> component.getName().equals("unlocked")));
  }

  @Test
  void parseAchievementIgnoresDeveloperNoteFromDefinitionJson() {
    AchievementDefinitionParser.parseAchievement(validDefinition());

    assertFalse(
        Arrays.stream(Achievement.class.getRecordComponents())
            .anyMatch(component -> component.getName().equals("developerNote")));
  }

  @Test
  void parseAchievementDefaultsMissingUnlockForAllToAllPlayers() {
    Achievement achievement = AchievementDefinitionParser.parseAchievement(validDefinition());

    assertTrue(achievement.forAll());
  }

  @Test
  void parseAchievementReadsFalseUnlockForAllBoolean() {
    Map<String, Object> definition = validDefinition();
    definition.put("unlockForAll", false);

    Achievement achievement = AchievementDefinitionParser.parseAchievement(definition);

    assertFalse(achievement.forAll());
  }

  @Test
  void parseAchievementRejectsNonBooleanUnlockForAll() {
    Map<String, Object> definition = validDefinition();
    definition.put("unlockForAll", "false");

    assertThrows(
        IllegalArgumentException.class,
        () -> AchievementDefinitionParser.parseAchievement(definition));
  }

  @Test
  void parseAchievementPreservesAllDefinitionFields() {
    Map<String, Object> definition = validDefinition();
    definition.put("imagePath", "  icon.png  ");
    definition.put("id", "  first  ");
    definition.put("hidden", false);
    definition.put("unlockForAll", false);
    definition.put("platinum", true);

    Achievement actual = AchievementDefinitionParser.parseAchievement(definition);

    assertEquals(new Achievement("icon.png", "first", false, false, true), actual);
  }

  @Test
  void parseAchievementUsesDefaultBooleanValues() {
    Map<String, Object> definition = Map.of("imagePath", "icon.png", "id", "first");

    Achievement actual = AchievementDefinitionParser.parseAchievement(definition);

    assertEquals(new Achievement("icon.png", "first", false, true, false), actual);
  }

  @ParameterizedTest
  @ValueSource(strings = {"imagePath", "id"})
  void parseAchievementRejectsMissingRequiredFields(String field) {
    Map<String, Object> definition = validDefinition();
    definition.remove(field);

    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class,
            () -> AchievementDefinitionParser.parseAchievement(definition));

    assertEquals("Missing achievement field: " + field, exception.getMessage());
  }

  @Test
  void parseAchievementPreservesBooleanConversionRules() {
    Map<String, Object> definition = validDefinition();
    definition.put("hidden", "TRUE");
    definition.put("platinum", "true");
    definition.put("unlockForAll", null);

    Achievement actual = AchievementDefinitionParser.parseAchievement(definition);

    assertTrue(actual.hidden());
    assertTrue(actual.platinum());
    assertTrue(actual.forAll());

    definition.put("unlockForAll", "true");
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class,
            () -> AchievementDefinitionParser.parseAchievement(definition));
    assertEquals("achievement field 'unlockForAll' must be a boolean", exception.getMessage());
  }

  @Test
  void parseAchievementRejectsNonObjectEntries() {
    IllegalArgumentException exception =
        assertThrows(
            IllegalArgumentException.class,
            () -> AchievementDefinitionParser.parseAchievement("invalid"));

    assertEquals("achievement entries must be JSON objects", exception.getMessage());
  }

  @Test
  void preservesAlreadyLoadedDefinitionsWhenLaterEntryIsInvalid(@TempDir Path directory)
      throws Exception {
    Path definitions = directory.resolve("definitions.json");
    Path status = directory.resolve("status.json");
    Files.writeString(
        definitions,
        """
        {
          "achievements": [
            {"id":"first","imagePath":"first.png"},
            {"imagePath":"invalid.png"},
            {"id":"third","imagePath":"third.png"}
          ]
        }
        """);
    Files.writeString(status, "{\"unlocked\":[\"first\"]}");
    AchievementStore store = new AchievementStore(definitions.toString(), status);

    IllegalArgumentException exception =
        assertThrows(IllegalArgumentException.class, store::hasDefinitions);
    assertEquals("Missing achievement field: id", exception.getMessage());

    // A second load would pick up the replacement definition.
    Files.writeString(definitions, "[{\"id\":\"first\",\"imagePath\":\"replacement.png\"}]");
    assertEquals(
        List.of(new Achievement("first.png", "first", false, true, false)),
        store.achievementsForMenu());
    assertTrue(store.definition("third").isEmpty());
    assertFalse(store.isUnlocked("first"));
  }

  @Test
  void saveStatusWritesFlatUnlockedList() throws Exception {
    Path statusPath = Files.createTempFile("achievement-unlock", ".json");
    Files.deleteIfExists(statusPath);
    AchievementStore store = new AchievementStore("unused.json", statusPath);
    addDefinition(store, achievement("lights_on"));

    store.unlock("lights_on");

    Map<String, Object> saved = JsonHandler.readJson(Files.readString(statusPath));
    assertEquals(List.of("lights_on"), saved.get("unlocked"));
  }

  @Test
  void corruptedStatusFileIsIgnored() throws Exception {
    Path statusPath = Files.createTempFile("achievement-unlock", ".json");
    Files.writeString(statusPath, "{ \"unlocked\": [\"lights_on\", }");
    AchievementStore store = new AchievementStore("unused.json", statusPath);
    addDefinition(store, achievement("lights_on"));

    assertFalse(store.isUnlocked("lights_on"));
  }

  private static Path statusPath(AchievementStore store) throws Exception {
    Field field = AchievementStore.class.getDeclaredField("statusPath");
    field.setAccessible(true);
    return (Path) field.get(store);
  }

  private static String definitionPath(AchievementStore store) throws Exception {
    Field field = AchievementStore.class.getDeclaredField("definitionPath");
    field.setAccessible(true);
    return (String) field.get(store);
  }

  @SuppressWarnings("unchecked")
  private static void addDefinition(AchievementStore store, Achievement achievement)
      throws Exception {
    Field field = AchievementStore.class.getDeclaredField("definitions");
    field.setAccessible(true);
    Map<String, Achievement> definitions = (Map<String, Achievement>) field.get(store);
    definitions.put(achievement.id(), achievement);
  }

  private static Achievement achievement(String id) {
    return new Achievement("icon.png", id, false, true, false);
  }

  private static Map<String, Object> validDefinition() {
    Map<String, Object> definition = new LinkedHashMap<>();
    definition.put("imagePath", "icon.png");
    definition.put("id", "test_achievement");
    definition.put("developerNote", "Static definition");
    definition.put("hidden", true);
    return definition;
  }
}
