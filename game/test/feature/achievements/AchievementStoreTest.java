package feature.achievements;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.utils.JsonHandler;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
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

  private static final String INVALID_DEFINITIONS =
      """
      {
        "achievements": [
          {"id":"first","imagePath":"first.png"},
          {"imagePath":"invalid.png"},
          {"id":"third","imagePath":"third.png"}
        ]
      }
      """;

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
  void retriesLoadingAfterInvalidDefinition(@TempDir Path directory) throws Exception {
    Path definitions = directory.resolve("definitions.json");
    Path status = directory.resolve("status.json");
    Files.writeString(definitions, INVALID_DEFINITIONS);
    Files.writeString(status, "{\"unlocked\":[\"third\"]}");
    AchievementStore store = new AchievementStore(definitions.toString(), status);

    IllegalArgumentException exception =
        assertThrows(IllegalArgumentException.class, store::hasDefinitions);
    assertEquals("Missing achievement field: id", exception.getMessage());

    Files.writeString(
        definitions,
        """
        [
          {"id":"second","imagePath":"second.png"},
          {"id":"third","imagePath":"third.png"}
        ]
        """);
    List<Achievement> reloaded = store.achievementsForMenu();
    assertAll(
        () ->
            assertEquals(
                List.of(
                    new Achievement("second.png", "second", false, true, false),
                    new Achievement("third.png", "third", false, true, false)),
                reloaded),
        () -> assertTrue(store.isUnlocked("third"), "Expected the saved unlock for third"),
        () -> assertFalse(store.isUnlocked("second")));
  }

  @Test
  void retriesLoadingAfterStatusReadFailure(@TempDir Path directory) throws Exception {
    Path definitions = directory.resolve("definitions.json");
    Path status = directory.resolve("status.json");
    Files.writeString(definitions, "[{\"id\":\"first\",\"imagePath\":\"icon.png\"}]");
    // Invalid UTF-8 fails during reading, before malformed JSON could be ignored.
    Files.write(status, new byte[] {(byte) 0xC3, 0x28});
    AchievementStore store = new AchievementStore(definitions.toString(), status);

    assertThrows(UncheckedIOException.class, store::hasDefinitions);

    Files.writeString(status, "{\"unlocked\":[\"first\"]}");
    assertTrue(store.isUnlocked("first"), "Expected the saved unlock after repairing the status");
  }

  @Test
  void doesNotOverwriteStatusAfterFailedLoading(@TempDir Path directory) throws Exception {
    Path definitions = directory.resolve("definitions.json");
    Path status = directory.resolve("status.json");
    Files.writeString(definitions, INVALID_DEFINITIONS);
    Files.writeString(status, "{\"unlocked\":[\"third\"]}");
    byte[] originalStatus = Files.readAllBytes(status);
    AchievementStore store = new AchievementStore(definitions.toString(), status);

    assertThrows(IllegalArgumentException.class, store::hasDefinitions);

    // Check the bytes even if the unlock unexpectedly succeeds.
    assertAll(
        () -> assertThrows(IllegalArgumentException.class, () -> store.unlock("first")),
        () -> {
          byte[] actualStatus = Files.readAllBytes(status);
          assertArrayEquals(
              originalStatus,
              actualStatus,
              () -> "Status after unlock: " + new String(actualStatus, StandardCharsets.UTF_8));
        });
  }

  @Test
  void doesNotReloadAfterSuccessfulInitialization(@TempDir Path directory) throws Exception {
    Path definitions = directory.resolve("definitions.json");
    Path status = directory.resolve("status.json");
    AchievementStore store = new AchievementStore(definitions.toString(), status);

    Files.writeString(definitions, "[{\"id\":\"first\",\"imagePath\":\"icon.png\"}]");
    Files.writeString(status, "{\"unlocked\":[]}");
    assertEquals(List.of(achievement("first")), store.achievementsForMenu());
    assertFalse(store.isUnlocked("first"));

    Files.writeString(definitions, "[{\"id\":\"second\",\"imagePath\":\"icon.png\"}]");
    Files.writeString(status, "{\"unlocked\":[\"first\"]}");
    assertEquals(List.of(achievement("first")), store.achievementsForMenu());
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
