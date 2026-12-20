package feature.systems;

import static org.junit.jupiter.api.Assertions.assertEquals;

import engine.Entity;
import engine.Game;
import engine.components.PositionComponent;
import engine.level.DungeonLevel;
import engine.level.Tile;
import engine.level.elements.ILevel;
import engine.level.loader.parsers.V2FormatParser;
import engine.level.utils.DesignLabel;
import engine.resources.Resources;
import engine.utils.Point;
import feature.components.BlockComponent;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testingUtils.CleanGame;

/**
 * Characterization tests for the {@link BlockSystem}.
 *
 * <p>The tests use a real level with a single row of four floor tiles (x = 0 to 3). Whether a tile
 * is blocked shows in the pathfinding: a path from the first to the last tile has four tiles, and
 * none at all if a tile in between is blocked.
 */
@CleanGame
public class BlockSystemTest {

  private final DungeonLevel level =
      new DungeonLevel(V2FormatParser.loadLevelLayout(List.of("FFFF")), DesignLabel.DEFAULT);
  private final BlockSystem system = new BlockSystem();

  @BeforeEach
  void setUp() {
    Resources.insert(ILevel.class, level);
    Game.add(system);
  }

  private Tile tile(final int x) {
    return level.tileAt(new Point(x + 0.5f, 0.5f)).orElseThrow();
  }

  private int pathLength(final int fromX, final int toX) {
    return level.findPath(tile(fromX), tile(toX)).getCount();
  }

  private static Entity blockAt(final float x) {
    Entity entity = new Entity();
    entity.add(new PositionComponent(new Point(x, 0.5f)));
    entity.add(new BlockComponent());
    return entity;
  }

  /** Adding a block entity removes its tile from the pathfinding. */
  @Test
  void addingBlockBlocksItsTile() {
    assertEquals(4, pathLength(0, 3));

    Game.add(blockAt(1.5f));

    assertEquals(0, pathLength(0, 3));
  }

  /** When the block moves to another tile, the old tile is free again and the new one blocked. */
  @Test
  void movingBlockFreesOldTileAndBlocksNewTile() {
    Entity block = blockAt(1.5f);
    Game.add(block);

    block.fetch(PositionComponent.class).orElseThrow().position(new Point(3.5f, 0.5f));
    system.execute();

    assertEquals(3, pathLength(0, 2));
    assertEquals(0, pathLength(0, 3));
  }

  /** Moving inside the same tile keeps that tile blocked. */
  @Test
  void movingInsideSameTileKeepsTileBlocked() {
    Entity block = blockAt(1.2f);
    Game.add(block);

    block.fetch(PositionComponent.class).orElseThrow().position(new Point(1.8f, 0.5f));
    system.execute();

    assertEquals(0, pathLength(0, 3));
  }

  /** Removing the BlockComponent frees the tile. */
  @Test
  void removingBlockComponentFreesTile() {
    Entity block = blockAt(1.5f);
    Game.add(block);

    block.remove(BlockComponent.class);

    assertEquals(4, pathLength(0, 3));
  }

  /** Removing the block entity from the game frees the tile. */
  @Test
  void removingBlockEntityFreesTile() {
    Entity block = blockAt(1.5f);
    Game.add(block);

    Game.remove(block);

    assertEquals(4, pathLength(0, 3));
  }
}
