package engine.level.elements.astar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.level.Tile;
import engine.level.elements.tile.FloorTile;
import engine.level.utils.Coordinate;
import engine.level.utils.DesignLabel;
import java.util.HashSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests the equality and hash code contract of TileConnection. */
public class TileConnectionEqualityTest {

  private Tile from;
  private Tile to;

  /** Creates the tiles used in the tests. */
  @BeforeEach
  void setup() {
    from = new FloorTile(new Coordinate(1, 2), DesignLabel.DEFAULT);
    to = new FloorTile(new Coordinate(4, 6), DesignLabel.DEFAULT);
  }

  /** Verifies that a connection is not equal to null. */
  @Test
  void equalsNullReturnsFalse() {
    TileConnection connection = new TileConnection(from, to);

    assertFalse(connection.equals(null));
  }

  /** Verifies that a connection equals itself. */
  @Test
  void equalsSameInstance() {
    TileConnection connection = new TileConnection(from, to);

    assertTrue(connection.equals(connection));
  }

  /** Verifies equality for connections with identical tile references. */
  @Test
  void equalsSameTileReferences() {
    TileConnection first = new TileConnection(from, to);
    TileConnection second = new TileConnection(from, to);

    assertEquals(first, second);
    assertEquals(second, first);
  }

  /** Verifies that equal connections have equal hash codes. */
  @Test
  void equalConnectionsHaveSameHashCode() {
    TileConnection first = new TileConnection(from, to);
    TileConnection second = new TileConnection(from, to);

    assertEquals(first, second);
    assertEquals(first.hashCode(), second.hashCode());
  }

  /** Verifies that connections are directed. */
  @Test
  void reversedConnectionsAreNotEqual() {
    TileConnection first = new TileConnection(from, to);
    TileConnection second = new TileConnection(to, from);

    assertFalse(first.equals(second));
  }

  /** Verifies that objects of unrelated types are not equal. */
  @Test
  void equalsDifferentObjectType() {
    TileConnection connection = new TileConnection(from, to);

    assertFalse(connection.equals("connection"));
  }

  /** Verifies that equal coordinates do not imply identical tile references. */
  @Test
  void differentTileInstancesAreNotEqual() {
    Tile fromCopy = new FloorTile(new Coordinate(1, 2), DesignLabel.DEFAULT);
    Tile toCopy = new FloorTile(new Coordinate(4, 6), DesignLabel.DEFAULT);

    TileConnection first = new TileConnection(from, to);
    TileConnection second = new TileConnection(fromCopy, toCopy);

    assertFalse(first.equals(second));
  }

  /** Verifies that a hash set recognizes equal connections. */
  @Test
  void hashSetRecognizesEqualConnections() {
    HashSet<TileConnection> connections = new HashSet<>();

    assertTrue(connections.add(new TileConnection(from, to)));
    assertFalse(connections.add(new TileConnection(from, to)));
    assertEquals(1, connections.size());
  }
}
