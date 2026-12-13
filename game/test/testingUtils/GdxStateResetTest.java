package testingUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link GdxStateReset}.
 *
 * <p>This class does not use {@link CleanGame}, because then the class under test would clean up
 * after its own tests. It saves and restores the fields of {@link Gdx} by reflection instead. The
 * reflection also finds fields that {@link GdxStateReset} does not know, for example after a libGDX
 * update.
 */
class GdxStateResetTest {

  private final Map<Field, Object> savedFields = new HashMap<>();

  @BeforeEach
  void saveGdxFields() throws IllegalAccessException {
    for (Field field : gdxFields()) {
      savedFields.put(field, field.get(null));
    }
  }

  @AfterEach
  void restoreGdxFields() throws IllegalAccessException {
    for (Map.Entry<Field, Object> entry : savedFields.entrySet()) {
      entry.getKey().set(null, entry.getValue());
    }
  }

  @Test
  void restoresEveryFieldOfGdxThatATestReplaced() throws IllegalAccessException {
    Map<Field, Object> before = new HashMap<>();
    for (Field field : gdxFields()) {
      before.put(field, mock(field.getType()));
      field.set(null, before.get(field));
    }
    GdxStateReset reset = new GdxStateReset();

    reset.before();
    for (Field field : gdxFields()) {
      field.set(null, mock(field.getType()));
    }
    reset.after();

    for (Field field : gdxFields()) {
      assertSame(before.get(field), field.get(null), field.getName());
    }
  }

  @Test
  void restoresFieldsThatATestSetToNull() {
    Input input = mock(Input.class);
    Graphics graphics = mock(Graphics.class);
    Gdx.input = input;
    Gdx.graphics = graphics;
    GdxStateReset reset = new GdxStateReset();

    reset.before();
    Gdx.input = null;
    Gdx.graphics = null;
    reset.after();

    assertSame(input, Gdx.input);
    assertSame(graphics, Gdx.graphics);
  }

  @Test
  void keepsTheFieldsUnchangedBeforeTheTest() {
    Input input = mock(Input.class);
    Gdx.input = input;

    new GdxStateReset().before();

    assertSame(input, Gdx.input);
  }

  @Test
  void isRegisteredForCleanGame() {
    assertTrue(
        ServiceLoader.load(TestStateReset.class).stream()
            .anyMatch(provider -> provider.type() == GdxStateReset.class));
  }

  /** Checks that the reflection in this test finds the fields at all. */
  @Test
  void findsTheStaticFieldsOfGdx() {
    assertFalse(gdxFields().isEmpty());
  }

  private static List<Field> gdxFields() {
    return Arrays.stream(Gdx.class.getFields())
        .filter(field -> Modifier.isStatic(field.getModifiers()))
        .filter(field -> !Modifier.isFinal(field.getModifiers()))
        .toList();
  }
}
