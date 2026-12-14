package feature.systems;

import engine.Entity;
import engine.System;
import engine.components.PositionComponent;
import engine.level.elements.ILevel;
import engine.resources.Res;
import engine.resources.Resources;
import engine.utils.Point;
import engine.utils.components.MissingComponentException;
import feature.components.BlockComponent;
import java.util.HashMap;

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
 * <p>If a {@link BlockComponent} gets removed, this system will free the respective tile.
 *
 * @see BlockComponent
 */
public final class BlockSystem extends System {

  private final Res<ILevel> level;
  private final HashMap<PositionComponent, Point> oldPositions;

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
    oldPositions = new HashMap<>();
  }

  private void onAdd(Entity entity) {
    BSData data = buildDataObject(entity);
    oldPositions.put(data.pc, data.pc.position());

    ILevel currentLevel = level.get().orElse(null);
    currentLevel.removeFromPathfinding(currentLevel.tileAt(data.pc.position()).orElse(null));
  }

  private void onRemove(Entity entity) {
    BSData data = buildDataObject(entity);
    oldPositions.remove(data.pc);

    ILevel currentLevel = level.get().orElse(null);
    currentLevel.addToPathfinding(currentLevel.tileAt(data.pc.position()).orElse(null));
  }

  /**
   * Executes the system, processing all entities with {@link BlockComponent} and {@link
   * PositionComponent}.
   *
   * <p>It updates the pathfinding if entities have moved since the last execution.
   */
  @Override
  public void execute() {
    ILevel currentLevel = level.get().orElse(null);

    filteredEntityStream(BlockComponent.class, PositionComponent.class)
        .map(this::buildDataObject)
        .forEach(data -> updateTiles(data, currentLevel));
  }

  /**
   * Updates the pathfinding by comparing the old and current positions of an entity.
   *
   * <p>If an entity has moved, it frees the old tile and blocks the new tile accordingly.
   *
   * @param data The data object containing entity information.
   * @param currentLevel The current level.
   */
  private void updateTiles(BSData data, ILevel currentLevel) {
    Point currentP = data.pc.position();
    Point oldP = oldPositions.get(data.pc);
    if (currentP.equals(oldP)) return;

    currentLevel.addToPathfinding(currentLevel.tileAt(oldP).orElse(null));
    currentLevel.removeFromPathfinding(currentLevel.tileAt(currentP).orElse(null));

    oldPositions.put(data.pc, currentP);
  }

  private BSData buildDataObject(Entity e) {
    PositionComponent pc =
        e.fetch(PositionComponent.class)
            .orElseThrow(() -> MissingComponentException.build(e, PositionComponent.class));
    return new BSData(e, pc);
  }

  private record BSData(Entity e, PositionComponent pc) {}
}
