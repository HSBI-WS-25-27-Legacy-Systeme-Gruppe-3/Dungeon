package feature.systems;

import com.badlogic.gdx.ai.pfa.Connection;
import com.badlogic.gdx.utils.Array;
import engine.Entity;
import engine.System;
import engine.components.PositionComponent;
import engine.level.Tile;
import engine.level.elements.ILevel;
import engine.resources.Res;
import engine.resources.Resources;
import engine.utils.components.MissingComponentException;
import feature.components.BlockComponent;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The BlockSystem manages the pathfinding by adding and removing tiles based on {@link
 * BlockComponent}-Entities.
 *
 * <p>Entities with the {@link BlockComponent} and {@link PositionComponent} will be processed by
 * this system.
 *
 * <p>The system takes the {@link PositionComponent#position()} of an entity and removes the tile
 * where the entity is placed from the pathfinding.
 *
 * <p>This system also checks for updated positions. If an entity moves, the tiles will be freed and
 * blocked accordingly.
 *
 * <p>A tile is removed from pathfinding when the first block occupies it and restored when the last
 * block leaves it.
 *
 * @see BlockComponent
 */
public final class BlockSystem extends System {

  private final Res<ILevel> level;
  private final Map<ILevel, LevelBlocks> levelBlocks = new WeakHashMap<>();

  /** Creates a new BlockSystem. */
  public BlockSystem() {
    this(Resources.level());
  }

  /**
   * Creates a new BlockSystem using the given level resource.
   *
   * @param level handle to the current level
   */
  BlockSystem(final Res<ILevel> level) {
    super(BlockComponent.class, PositionComponent.class);
    this.level = level;
    this.onEntityAdd = this::onAdd;
    this.onEntityRemove = this::onRemove;
  }

  private void onAdd(Entity entity) {
    ILevel currentLevel = level.get().orElse(null);
    if (currentLevel == null) return;

    blocksFor(currentLevel).update(positionOf(entity), currentLevel);
  }

  private void onRemove(Entity entity) {
    ILevel currentLevel = level.get().orElse(null);
    if (currentLevel == null) return;

    LevelBlocks blocks = levelBlocks.get(currentLevel);
    if (blocks == null) return;

    blocks.remove(positionOf(entity), currentLevel);
    if (blocks.oldPositions.isEmpty()) levelBlocks.remove(currentLevel);
  }

  /**
   * Executes the system, processing all entities with {@link BlockComponent} and {@link
   * PositionComponent}.
   *
   * <p>Updates occupied tiles and reconciles blocks that were removed while no level was available.
   */
  @Override
  public void execute() {
    ILevel currentLevel = level.get().orElse(null);
    if (currentLevel == null) return;

    LevelBlocks blocks = blocksFor(currentLevel);
    Set<PositionComponent> active = Collections.newSetFromMap(new IdentityHashMap<>());
    filteredEntityStream(BlockComponent.class, PositionComponent.class)
        .map(this::positionOf)
        .forEach(
            position -> {
              active.add(position);
              blocks.update(position, currentLevel);
            });

    blocks.removeMissing(active, currentLevel);
    if (blocks.oldPositions.isEmpty()) levelBlocks.remove(currentLevel);
  }

  private LevelBlocks blocksFor(ILevel currentLevel) {
    return levelBlocks.computeIfAbsent(currentLevel, ignored -> new LevelBlocks());
  }

  private PositionComponent positionOf(Entity entity) {
    return entity
        .fetch(PositionComponent.class)
        .orElseThrow(() -> MissingComponentException.build(entity, PositionComponent.class));
  }

  /** Tracks the tiles occupied by blocks in one level. */
  private static final class LevelBlocks {

    private final Map<PositionComponent, Tile> oldPositions = new IdentityHashMap<>();
    private final Map<Tile, Integer> blocksPerTile = new IdentityHashMap<>();

    private void update(PositionComponent position, ILevel currentLevel) {
      Tile oldTile = oldPositions.get(position);
      Tile newTile = currentLevel.tileAt(position.position()).orElse(null);
      if (oldTile == newTile) return;

      remove(position, currentLevel);

      if (newTile != null) {
        if (blocksPerTile.merge(newTile, 1, Integer::sum) == 1) {
          currentLevel.removeFromPathfinding(newTile);
        }
        oldPositions.put(position, newTile);
      }
    }

    private void remove(PositionComponent position, ILevel currentLevel) {
      Tile oldTile = oldPositions.remove(position);
      if (oldTile != null) release(oldTile, currentLevel);
    }

    private void removeMissing(Set<PositionComponent> active, ILevel currentLevel) {
      oldPositions
          .entrySet()
          .removeIf(
              entry -> {
                if (active.contains(entry.getKey())) return false;

                release(entry.getValue(), currentLevel);
                return true;
              });
    }

    private void release(Tile tile, ILevel currentLevel) {
      int remaining = blocksPerTile.get(tile) - 1;
      if (remaining > 0) {
        blocksPerTile.put(tile, remaining);
        return;
      }

      blocksPerTile.remove(tile);
      currentLevel.addToPathfinding(tile);

      // Adding a tile can reconnect neighbouring tiles that are still blocked.
      // Remove those incoming connections without removing their nodes a second time.
      Array<Connection<Tile>> connections = tile.connections();
      for (int i = connections.size - 1; i >= 0; i--) {
        if (blocksPerTile.containsKey(connections.get(i).getToNode())) {
          connections.removeIndex(i);
        }
      }
    }
  }
}
