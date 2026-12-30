package feature.ai.idle;

import com.badlogic.gdx.ai.pfa.GraphPath;
import engine.Entity;
import engine.Game;
import engine.components.PositionComponent;
import engine.level.Tile;
import engine.level.utils.LevelUtils;
import engine.utils.Point;
import engine.utils.components.MissingComponentException;
import feature.ai.AIUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Implements an idle AI that lets the entity walk a specific path.
 *
 * <p>There are different modes. The entity can walk to random checkpoints, looping the same path or
 * walking the path back and forth.
 */
public final class PatrolWalk implements Consumer<Entity> {

  private static final Random RANDOM = new Random();
  private final List<Tile> checkpoints = new ArrayList<>();
  private final int numberCheckpoints;
  private final int pauseFrames;
  private final float radius;
  private final MODE mode;
  private GraphPath<Tile> currentPath;
  private boolean initialized = false;
  private boolean forward = true;
  private int frameCounter = -1;
  private int currentCheckpoint = 0;

  /**
   * Creates a patrol with randomly selected checkpoints around the entity.
   *
   * <p>The patrol selects its checkpoints once during initialization. If fewer accessible tiles are
   * available than requested, it uses all of them.
   *
   * @param radius Max distance from the entity to walk.
   * @param numberCheckpoints Maximum number of checkpoints to visit.
   * @param pauseTime Time in milliseconds to wait at a checkpoint.
   * @param mode Order in which to visit the checkpoints.
   */
  public PatrolWalk(float radius, int numberCheckpoints, int pauseTime, final MODE mode) {
    this.radius = radius;
    this.numberCheckpoints = numberCheckpoints;
    this.pauseFrames = pauseTime / (1000 / Game.frameRate());
    this.mode = mode;
  }

  private void init(final Entity entity) {
    initialized = true;
    PositionComponent position =
        entity
            .fetch(PositionComponent.class)
            .orElseThrow(() -> MissingComponentException.build(entity, PositionComponent.class));
    Point center = position.position();
    if (numberCheckpoints <= 0 || Game.tileAt(center).isEmpty()) {
      return;
    }

    List<Tile> accessibleTiles = new ArrayList<>(LevelUtils.accessibleTilesInRange(center, radius));
    Collections.shuffle(accessibleTiles, RANDOM);
    int count = Math.min(numberCheckpoints, accessibleTiles.size());
    checkpoints.addAll(accessibleTiles.subList(0, count));
  }

  @Override
  public void accept(final Entity entity) {
    if (!initialized) this.init(entity);
    if (this.checkpoints.isEmpty()) {
      initialized = false;
      return;
    }
    PositionComponent position =
        entity
            .fetch(PositionComponent.class)
            .orElseThrow(() -> MissingComponentException.build(entity, PositionComponent.class));

    if (currentPath != null && !AIUtils.pathFinished(entity, currentPath)) {
      if (AIUtils.pathLeft(entity, currentPath)) {
        currentPath =
            LevelUtils.calculatePath(
                position.position(), this.checkpoints.get(currentCheckpoint).position());
      }
      AIUtils.followPath(entity, currentPath);
      return;
    }

    if (currentPath != null && AIUtils.pathFinished(entity, currentPath)) {
      frameCounter = 0;
      currentPath = null;
      return;
    }

    if (frameCounter++ < pauseFrames && frameCounter != -1) {
      return;
    }

    // HERE: (Path to checkpoint finished + pause time over) OR currentPath = null
    this.frameCounter = -1;

    switch (mode) {
      case RANDOM -> {
        Random rnd = new Random();
        currentCheckpoint = rnd.nextInt(checkpoints.size());
        currentPath =
            LevelUtils.calculatePath(
                position.position(), this.checkpoints.get(currentCheckpoint).position());
      }
      case LOOP -> {
        currentCheckpoint = (currentCheckpoint + 1) % checkpoints.size();
        currentPath =
            LevelUtils.calculatePath(
                position.position(), this.checkpoints.get(currentCheckpoint).position());
      }
      case BACK_AND_FORTH -> {
        if (checkpoints.size() == 1) {
          currentCheckpoint = 0;
        } else if (forward) {
          currentCheckpoint += 1;
          if (currentCheckpoint == checkpoints.size()) {
            forward = false;
            currentCheckpoint = checkpoints.size() - 2;
          }
        } else {
          currentCheckpoint -= 1;
          if (currentCheckpoint == -1) {
            forward = true;
            currentCheckpoint = 1;
          }
        }
        currentPath =
            LevelUtils.calculatePath(
                position.position(), this.checkpoints.get(currentCheckpoint).position());
      }
      default -> {}
    }
  }

  /** Determines the order in which the patrol visits checkpoints. */
  public enum MODE {
    /** Walks to a random checkpoint. */
    RANDOM,

    /** Looping the same path over and over again. */
    LOOP,

    /** Walks the path forward and then backward. */
    BACK_AND_FORTH
  }
}
