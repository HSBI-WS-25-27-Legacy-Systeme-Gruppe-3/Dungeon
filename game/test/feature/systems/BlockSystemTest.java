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

  /** Multiple blocks on one tile remove only one node and restore it once. */
  @Test
  void multipleBlocksOnSameTileChangeNodeCountOnlyOnce() {
    int initialNodeCount = level.getNodeCount();
    Entity first = blockAt(1.2f);
    Entity second = blockAt(1.8f);
    Game.add(first);
    Game.add(second);

    assertEquals(initialNodeCount - 1, level.getNodeCount());
    assertEquals(0, pathLength(0, 3));

    Game.remove(first);
    Game.remove(second);

    assertEquals(initialNodeCount, level.getNodeCount());
    assertEquals(4, pathLength(0, 3));
  }

  /** Removing one block leaves the shared tile blocked until the last block is removed. */
  @Test
  void removingOneOfTwoBlocksKeepsTileBlocked() {
    Entity first = blockAt(1.5f);
    Entity second = blockAt(1.5f);
    Game.add(first);
    Game.add(second);

    first.remove(BlockComponent.class);

    assertEquals(0, pathLength(0, 3));

    Game.remove(second);

    assertEquals(4, pathLength(0, 3));
  }

  /** Removing a moved block before the next tick frees its previously blocked tile. */
  @Test
  void removingMovedBlockBeforeExecuteFreesOldTile() {
    int initialNodeCount = level.getNodeCount();
    Entity block = blockAt(1.5f);
    Game.add(block);

    block.fetch(PositionComponent.class).orElseThrow().position(new Point(2.5f, 0.5f));
    Game.remove(block);

    assertEquals(initialNodeCount, level.getNodeCount());
    assertEquals(4, pathLength(0, 3));
  }

  /** Moving one of two blocks does not free the tile occupied by the other block. */
  @Test
  void movingOneOfTwoBlocksKeepsOldTileBlocked() {
    Entity moving = blockAt(1.5f);
    Entity stationary = blockAt(1.5f);
    Game.add(moving);
    Game.add(stationary);

    moving.fetch(PositionComponent.class).orElseThrow().position(new Point(3.5f, 0.5f));
    system.execute();

    assertEquals(0, tile(0).connections().size);
    assertEquals(0, pathLength(0, 2));
    assertEquals(0, pathLength(0, 3));

    Game.remove(moving);

    assertEquals(0, pathLength(0, 3));

    Game.remove(stationary);

    assertEquals(4, pathLength(0, 3));
  }

  /** Moving onto an occupied neighbouring tile keeps the shared tile disconnected. */
  @Test
  void movingBlockOntoOccupiedNeighborKeepsTileBlocked() {
    int initialNodeCount = level.getNodeCount();
    Entity moving = blockAt(1.5f);
    Entity stationary = blockAt(2.5f);
    Game.add(moving);
    Game.add(stationary);

    moving.fetch(PositionComponent.class).orElseThrow().position(new Point(2.5f, 0.5f));
    system.execute();

    assertEquals(initialNodeCount - 1, level.getNodeCount());
    assertEquals(1, tile(1).connections().size);
    assertEquals(0, pathLength(0, 3));

    Game.remove(moving);

    assertEquals(0, pathLength(0, 3));

    Game.remove(stationary);

    assertEquals(initialNodeCount, level.getNodeCount());
    assertEquals(4, pathLength(0, 3));
  }

  /** Adding a block outside the level does not modify the graph. */
  @Test
  void addingAndRemovingBlockOutsideLevelLeavesPathfindingUnchanged() {
    int initialNodeCount = level.getNodeCount();
    Entity block = blockAt(10.5f);
    Game.add(block);
    system.execute();

    assertEquals(initialNodeCount, level.getNodeCount());
    assertEquals(4, pathLength(0, 3));

    Game.remove(block);

    assertEquals(initialNodeCount, level.getNodeCount());
    assertEquals(4, pathLength(0, 3));
  }

  /** Blocks leaving and entering the level update only valid tiles. */
  @Test
  void movingBlockOutsideLevelAndBackUpdatesValidTiles() {
    int initialNodeCount = level.getNodeCount();
    Entity block = blockAt(1.5f);
    Game.add(block);

    block.fetch(PositionComponent.class).orElseThrow().position(new Point(10.5f, 0.5f));
    system.execute();

    assertEquals(initialNodeCount, level.getNodeCount());
    assertEquals(4, pathLength(0, 3));

    block.fetch(PositionComponent.class).orElseThrow().position(new Point(1.5f, 0.5f));
    system.execute();

    assertEquals(initialNodeCount - 1, level.getNodeCount());
    assertEquals(0, pathLength(0, 3));
  }

  /** Adding, moving and removing a block without a level must not throw. */
  @Test
  void handlesBlockLifecycleWithoutLevel() {
    Resources.remove(ILevel.class);
    try {
      Entity block = blockAt(1.5f);
      Game.add(block);
      block.fetch(PositionComponent.class).orElseThrow().position(new Point(2.5f, 0.5f));
      system.execute();
      Game.remove(block);
    } finally {
      Resources.insert(ILevel.class, level);
    }

    assertEquals(4, pathLength(0, 3));
  }

  /** A previously registered block can be moved and removed after the level is unavailable. */
  @Test
  void movingAndRemovingExistingBlockWithoutLevelDoesNotThrow() {
    Entity block = blockAt(1.5f);
    Game.add(block);

    Resources.remove(ILevel.class);
    try {
      block.fetch(PositionComponent.class).orElseThrow().position(new Point(2.5f, 0.5f));
      system.execute();
      Game.remove(block);
    } finally {
      Resources.insert(ILevel.class, level);
    }
  }
}
