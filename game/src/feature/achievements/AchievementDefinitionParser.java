package feature.achievements;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Parses and validates individual achievement definitions. */
final class AchievementDefinitionParser {

  private static final String KEY_IMAGE_PATH = "imagePath";
  private static final String KEY_ID = "id";
  private static final String KEY_HIDDEN = "hidden";
  private static final String KEY_UNLOCK_FOR_ALL = "unlockForAll";
  private static final String KEY_PLATINUM = "platinum";

  private AchievementDefinitionParser() {}

  /**
   * Parses a single achievement definition.
   *
   * @param node the deserialized achievement definition
   * @return the parsed achievement
   * @throws IllegalArgumentException if the definition is invalid
   */
  static Achievement parseAchievement(Object node) {
    if (!(node instanceof Map<?, ?> rawMap)) {
      throw new IllegalArgumentException("achievement entries must be JSON objects");
    }
    Map<String, Object> map = asStringObjectMap(rawMap);
    String imagePath = stringValue(map, KEY_IMAGE_PATH);
    String id = stringValue(map, KEY_ID);
    boolean hidden = booleanValue(map, KEY_HIDDEN);
    boolean forAll = unlockForAll(map.get(KEY_UNLOCK_FOR_ALL));
    boolean platinum = booleanValue(map, KEY_PLATINUM);
    return new Achievement(imagePath, id, hidden, forAll, platinum);
  }

  private static boolean unlockForAll(Object value) {
    if (value == null) {
      return true;
    }
    if (value instanceof Boolean bool) {
      return bool;
    }
    throw new IllegalArgumentException("achievement field 'unlockForAll' must be a boolean");
  }

  private static Map<String, Object> asStringObjectMap(Map<?, ?> rawMap) {
    Map<String, Object> result = new LinkedHashMap<>();
    rawMap.forEach((key, value) -> result.put(String.valueOf(key), value));
    return result;
  }

  private static String stringValue(Map<String, Object> map, String key) {
    return optionalStringValue(map, key)
        .orElseThrow(() -> new IllegalArgumentException("Missing achievement field: " + key));
  }

  private static Optional<String> optionalStringValue(Map<String, Object> map, String key) {
    Object value = map.get(key);
    if (value == null) {
      return Optional.empty();
    }
    String text = String.valueOf(value).trim();
    return text.isEmpty() ? Optional.empty() : Optional.of(text);
  }

  private static boolean booleanValue(Map<String, Object> map, String key) {
    Object value = map.get(key);
    if (value instanceof Boolean bool) {
      return bool;
    }
    if (value instanceof String text) {
      return Boolean.parseBoolean(text);
    }
    return false;
  }
}
