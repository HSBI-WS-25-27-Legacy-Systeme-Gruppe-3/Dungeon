package engine.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.level.elements.tile.DoorTile;
import engine.level.elements.tile.ExitTile;
import engine.level.elements.tile.FloorTile;
import engine.level.elements.tile.SkipTile;
import engine.level.elements.tile.WallTile;
import engine.level.utils.Coordinate;
import engine.level.utils.DesignLabel;
import engine.level.utils.LevelElement;
import engine.utils.Direction;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests for the {@link Tile} class. */
public class TileTest {
  /** Unbound copies at the same position obey the equality and hash-code contracts. */
  @Test
  public void unboundTilesAtSamePositionAreEqual() {
    Tile first = new FloorTile(new Coordinate(1, 2), DesignLabel.DEFAULT);
    Tile second = new FloorTile(new Coordinate(1, 2), DesignLabel.DEFAULT);
    Tile third = new FloorTile(new Coordinate(1, 2), DesignLabel.DEFAULT);

    assertEquals(first, first);
    assertEquals(first, second);
    assertEquals(second, first);
    assertEquals(second, third);
    assertEquals(first, third);
    assertEquals(first.hashCode(), second.hashCode());
  }

  /** Comparing a tile with null or a different kind of object returns false. */
  @Test
  public void tilesRejectNullAndOtherObjects() {
    Tile tile = new FloorTile(new Coordinate(1, 2), DesignLabel.DEFAULT);

    assertFalse(tile.equals(null));
    assertFalse(tile.equals(new Coordinate(1, 2)));
  }

  /** Both coordinate axes distinguish tiles. */
  @Test
  public void differentPositionsAreNotEqual() {
    Tile tile = new FloorTile(new Coordinate(1, 2), DesignLabel.DEFAULT);

    assertNotEquals(tile, new FloorTile(new Coordinate(2, 2), DesignLabel.DEFAULT));
    assertNotEquals(tile, new FloorTile(new Coordinate(1, 3), DesignLabel.DEFAULT));
  }

  /** Different concrete tile types at the same position remain distinct. */
  @Test
  public void differentTileTypesAreNotEqual() {
    Tile floor = new FloorTile(new Coordinate(1, 2), DesignLabel.DEFAULT);
    Tile wall = new WallTile(new Coordinate(1, 2), DesignLabel.DEFAULT);

    assertNotEquals(floor, wall);
    assertNotEquals(wall, floor);
  }

  /** Identical positions in different level instances represent separate cells. */
  @Test
  public void levelsKeepSameCoordinatesSeparate() {
    Tile first = new FloorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    Tile second = new FloorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    new DungeonLevel(new Tile[][] {{first}});
    new DungeonLevel(new Tile[][] {{second}});

    assertNotEquals(first, second);
    assertNotEquals(second, first);
    Map<Tile, String> cells = new HashMap<>();
    cells.put(first, "first level");
    cells.put(second, "second level");
    assertEquals(2, cells.size());
    assertEquals("first level", cells.get(first));
    assertEquals("second level", cells.get(second));
  }

  /** Equivalent copies can look up and remove the same entry in hash collections. */
  @Test
  public void equivalentTilesShareCollectionEntries() {
    Tile tile = new FloorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    DungeonLevel level = new DungeonLevel(new Tile[][] {{tile}});
    Tile copy = new FloorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    copy.level(level);
    Set<Tile> cells = new HashSet<>();
    cells.add(tile);
    Map<Tile, String> values = new HashMap<>();
    values.put(tile, "visited");

    assertEquals(tile, copy);
    assertEquals(tile.hashCode(), copy.hashCode());
    assertFalse(cells.add(copy));
    assertTrue(cells.contains(copy));
    assertEquals("visited", values.get(copy));
    assertTrue(cells.remove(copy));
    assertTrue(cells.isEmpty());
  }

  /** Assigning the level during initialization does not move a key to another hash bucket. */
  @Test
  public void bindingTileToLevelKeepsHashCollectionsUsable() {
    Tile tile = new FloorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    int originalHash = tile.hashCode();
    Set<Tile> cells = new HashSet<>();
    cells.add(tile);
    Map<Tile, String> values = new HashMap<>();
    values.put(tile, "visited");

    new DungeonLevel(new Tile[][] {{tile}});

    assertEquals(originalHash, tile.hashCode());
    assertTrue(cells.contains(tile));
    assertEquals("visited", values.get(tile));
    assertTrue(cells.remove(tile));
  }

  /** An unbound tile does not represent a cell already assigned to a level. */
  @Test
  public void unboundAndBoundTilesAreDistinct() {
    Tile tile = new FloorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    Tile copy = new FloorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    new DungeonLevel(new Tile[][] {{tile}});

    assertNotEquals(tile, copy);
    assertNotEquals(copy, tile);
  }

  /** Appearance, accessibility and pathfinding metadata do not change cell identity. */
  @Test
  public void mutableTileStateKeepsIdentity() {
    Tile tile = new FloorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    DungeonLevel level = new DungeonLevel(new Tile[][] {{tile}});
    Tile copy = new FloorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    copy.level(level);
    Map<Tile, String> values = new HashMap<>();
    values.put(tile, "visited");
    int originalHash = tile.hashCode();

    tile.designLabel(DesignLabel.FIRE);
    tile.visible(false);
    tile.tintColor(0x12345678);
    tile.index(17);
    tile.levelElement(LevelElement.WALL);
    tile.addConnection(new FloorTile(new Coordinate(1, 0), DesignLabel.DEFAULT));

    assertEquals(tile, copy);
    assertEquals(originalHash, tile.hashCode());
    assertEquals("visited", values.get(copy));
  }

  /** Changing a door's state preserves its identity and hash collection lookups. */
  @Test
  public void doorStateDoesNotAffectCollectionLookup() {
    DoorTile door = new DoorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    DoorTile copy = new DoorTile(new Coordinate(0, 0), DesignLabel.DEFAULT);
    Map<Tile, String> values = new HashMap<>();
    values.put(door, "visited");
    int originalHash = door.hashCode();

    door.close();
    door.hidden(true);

    assertEquals(door, copy);
    assertEquals(originalHash, door.hashCode());
    assertEquals("visited", values.get(copy));
  }

  /** WTF? . */
  @Test
  public void test_isAccessible() {
    Coordinate dummyCoordinate = new Coordinate(0, 0);
    Tile wall = new WallTile(dummyCoordinate, DesignLabel.DEFAULT);
    Tile floor = new FloorTile(dummyCoordinate, DesignLabel.DEFAULT);
    Tile exit = new ExitTile(dummyCoordinate, DesignLabel.DEFAULT);
    Tile start = new FloorTile(dummyCoordinate, DesignLabel.DEFAULT);
    Tile skip = new SkipTile(dummyCoordinate, DesignLabel.DEFAULT);
    assertTrue(floor.isAccessible());
    assertTrue(exit.isAccessible());
    assertTrue(start.isAccessible());
    assertFalse(wall.isAccessible());
    assertFalse(skip.isAccessible());
  }

  /** WTF? . */
  @Test
  public void test_directionTo() {
    Tile north = new FloorTile(new Coordinate(0, 1), DesignLabel.DEFAULT);
    Tile south = new FloorTile(new Coordinate(0, -1), DesignLabel.DEFAULT);
    Tile east = new FloorTile(new Coordinate(1, 0), DesignLabel.DEFAULT);
    Tile west = new FloorTile(new Coordinate(-1, 0), DesignLabel.DEFAULT);
    Tile northEast = new FloorTile(new Coordinate(1, 1), DesignLabel.DEFAULT);
    Tile northWest = new FloorTile(new Coordinate(-1, 1), DesignLabel.DEFAULT);
    Tile southEast = new FloorTile(new Coordinate(1, -1), DesignLabel.DEFAULT);
    Tile southWest = new FloorTile(new Coordinate(-1, -1), DesignLabel.DEFAULT);

    Direction[] northToSouth = north.directionTo(south);
    assertEquals(1, northToSouth.length);
    assertEquals(Direction.DOWN, northToSouth[0]);

    Direction[] southToNorth = south.directionTo(north);
    assertEquals(1, southToNorth.length);
    assertEquals(Direction.UP, southToNorth[0]);

    Direction[] eastToWest = east.directionTo(west);
    assertEquals(1, eastToWest.length);
    assertEquals(Direction.LEFT, eastToWest[0]);

    Direction[] westToEast = west.directionTo(east);
    assertEquals(1, westToEast.length);
    assertEquals(Direction.RIGHT, westToEast[0]);

    Direction[] southEastToNorthWest = southEast.directionTo(northWest);
    assertEquals(2, southEastToNorthWest.length);
    assertEquals(Direction.LEFT, southEastToNorthWest[0]);
    assertEquals(Direction.UP, southEastToNorthWest[1]);

    Direction[] southWestToNorthEast = southWest.directionTo(northEast);
    assertEquals(2, southWestToNorthEast.length);
    assertEquals(Direction.RIGHT, southWestToNorthEast[0]);
    assertEquals(Direction.UP, southWestToNorthEast[1]);

    Direction[] northEastToSouthWest = northEast.directionTo(southWest);
    assertEquals(2, northEastToSouthWest.length);
    assertEquals(Direction.LEFT, northEastToSouthWest[0]);
    assertEquals(Direction.DOWN, northEastToSouthWest[1]);

    Direction[] northWestToSouthEast = northWest.directionTo(southEast);
    assertEquals(2, northWestToSouthEast.length);
    assertEquals(Direction.RIGHT, northWestToSouthEast[0]);
    assertEquals(Direction.DOWN, northWestToSouthEast[1]);
  }
}
