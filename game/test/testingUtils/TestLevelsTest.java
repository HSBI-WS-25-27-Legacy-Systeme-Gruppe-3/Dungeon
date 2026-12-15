package testingUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import engine.Game;
import engine.level.DungeonLevel;
import engine.level.loader.DungeonLoader;
import engine.level.utils.Coordinate;
import engine.level.utils.LevelElement;
import engine.systems.LevelSystem;
import engine.utils.IVoidFunction;
import org.junit.jupiter.api.Test;

@CleanGame
class TestLevelsTest {

  private static LevelElement elementAt(DungeonLevel level, int x, int y) {
    return level.tileAt(new Coordinate(x, y)).orElseThrow().levelElement();
  }

  @Test
  void loadedLevelBecomesTheCurrentLevel() {
    DungeonLevel level = TestLevels.load("empty_room");
    assertSame(level, Game.currentLevel().orElseThrow());
  }

  @Test
  void emptyRoomHasFloorInsideAndWallsAround() {
    DungeonLevel level = TestLevels.load("empty_room");
    assertEquals(9, level.floorTiles().size());
    assertEquals(16, level.wallTiles().size());
    assertEquals(new Coordinate(2, 2), level.startTile().orElseThrow().coordinate());
  }

  @Test
  void obstacleRoomHasAWallInTheMiddle() {
    DungeonLevel level = TestLevels.load("obstacle_room");
    assertEquals(LevelElement.WALL, elementAt(level, 3, 2));
    assertEquals(LevelElement.FLOOR, elementAt(level, 2, 2));
  }

  @Test
  void exitRoomHasAnExitInTheMiddle() {
    DungeonLevel level = TestLevels.load("exit_room");
    assertEquals(new Coordinate(2, 2), level.endTile().orElseThrow().coordinate());
  }

  @Test
  void unknownLevelIsRejected() {
    assertThrows(IllegalArgumentException.class, () -> TestLevels.load("missing_room"));
  }

  @Test
  void firstAsciiRowIsTheTopOfTheLevel() {
    DungeonLevel level = TestLevels.fromAscii("WW", "FW");
    assertEquals(LevelElement.FLOOR, elementAt(level, 0, 0));
    assertEquals(LevelElement.WALL, elementAt(level, 0, 1));
  }

  @Test
  void unloadRemovesTheLevel() {
    TestLevels.load("empty_room");
    TestLevels.unload();
    assertTrue(Game.currentLevel().isEmpty());
    assertTrue(DungeonLoader.levelOrder().isEmpty());
  }

  @Test
  void loaderPointsToTheLastLoadedLevel() {
    TestLevels.load("exit_room");
    TestLevels.load("empty_room");
    assertEquals("empty_room", DungeonLoader.currentLevel());
  }

  @Test
  void callbackOfRegisteredLevelSystemRuns() {
    IVoidFunction onLevelLoad = mock(IVoidFunction.class);
    LevelSystem system = new LevelSystem();
    system.onLevelLoad(onLevelLoad);
    Game.add(system);
    TestLevels.load("empty_room");
    verify(onLevelLoad).execute();
  }
}
