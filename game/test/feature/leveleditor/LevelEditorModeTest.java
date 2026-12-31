package feature.leveleditor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.level.DungeonLevel;
import engine.level.elements.ILevel;
import engine.level.utils.DesignLabel;
import engine.level.utils.LevelElement;
import engine.resources.Res;
import engine.utils.Point;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** Tests for the level access of {@link LevelEditorMode} with an injected level handle. */
class LevelEditorModeTest {

  private static final LevelElement F = LevelElement.FLOOR;

  private DungeonLevel level;

  /** Creates a small floor-only level. */
  @BeforeEach
  void setup() {
    level =
        new DungeonLevel(
            new LevelElement[][] {{F, F, F}, {F, F, F}, {F, F, F}}, DesignLabel.DEFAULT);
  }

  /** The level is taken from the given handle. */
  @Test
  void getLevelReturnsLevelFromHandle() {
    assertSame(level, mode(Res.of(level)).getLevel());
  }

  /** Without a level an exception is thrown. */
  @Test
  void getLevelWithoutLevelThrows() {
    LevelEditorMode mode = mode(Res.empty());

    assertThrows(IllegalStateException.class, mode::getLevel);
  }

  /** The level editor only works with a DungeonLevel. */
  @Test
  void getLevelWithOtherLevelTypeThrows() {
    LevelEditorMode mode = mode(Res.of(Mockito.mock(ILevel.class)));

    assertThrows(IllegalStateException.class, mode::getLevel);
  }

  /** Without a level no tile can be set. */
  @Test
  void setTileWithoutLevelReturnsFalse() {
    assertFalse(mode(Res.empty()).setTile(new Point(1, 1), LevelElement.WALL));
  }

  /** A tile is changed in the level of the given handle. */
  @Test
  void setTileChangesTileInLevelFromHandle() {
    boolean changed = mode(Res.of(level)).setTile(new Point(1, 1), LevelElement.WALL);

    assertTrue(changed);
    assertEquals(LevelElement.WALL, level.tileAt(new Point(1, 1)).orElseThrow().levelElement());
  }

  private static LevelEditorMode mode(Res<ILevel> handle) {
    return new LevelEditorMode("test", () -> {}, handle) {
      @Override
      public void execute() {}

      @Override
      public void onEnter() {}

      @Override
      public void onExit() {}

      @Override
      public Map<Integer, String> getControls() {
        return Map.of();
      }
    };
  }
}
