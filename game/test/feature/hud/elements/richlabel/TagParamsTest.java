package feature.hud.elements.richlabel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Regression tests for parsing named tag parameters and bare flags. */
class TagParamsTest {

  @ParameterizedTest
  @ValueSource(strings = {"name = \"Bob\"", "name =\"Bob\"", "name= \"Bob\"", "name=\"Bob\""})
  void parsesQuotedNameWithOptionalWhitespaceAroundEquals(String raw) {
    TagParams params = parse(raw);

    assertEquals(Map.of("name", "Bob"), params.values());
    assertTrue(params.booleans().isEmpty());
  }

  @Test
  void preservesQuotedWhitespaceAndEqualsSignsBetweenFlags() {
    TagParams params = parse("  noGapLeft path = \"file = one.png\" scale\t=\t1.5 noGapRight  ");

    assertEquals("file = one.png", params.getString("path", ""));
    assertEquals(1.5f, params.getFloat("scale", 0f));
    assertEquals(Set.of("noGapLeft", "noGapRight"), params.booleans());
  }

  @Test
  void preservesEscapedQuotesAndFollowingFlag() {
    TagParams params = parse("text=\"a \\\"b\\\" c\" outline");

    assertEquals("a \"b\" c", params.getString("text", ""));
    assertTrue(params.getBoolean("outline"));
  }

  @Test
  void skipsStrayEqualsSignsAndContinuesWithTheNextKey() {
    TagParams params = parse("= = code=42 outline");

    assertEquals(Map.of("code", "42", "outline", ""), params.values());
    assertEquals(Set.of("outline"), params.booleans());
  }

  @Test
  void keepsAnExplicitEmptyValueDistinctFromABareFlag() {
    TagParams params = parse("name=");

    assertEquals(Map.of("name", ""), params.values());
    assertTrue(params.booleans().isEmpty());
  }

  @Test
  void parsesUnquotedValueWithWhitespaceBeforeEquals() {
    TagParams params = parse(" speed =2");

    assertEquals(Map.of("speed", "2"), params.values());
    assertTrue(params.booleans().isEmpty());
  }

  private static TagParams parse(String raw) {
    return assertTimeoutPreemptively(Duration.ofSeconds(2), () -> TagParams.parse(raw));
  }
}
