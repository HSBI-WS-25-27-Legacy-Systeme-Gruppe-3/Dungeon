package engine.collision;

import engine.Entity;
import engine.Game;
import engine.components.CollideComponent;
import engine.components.PlayerComponent;
import engine.systems.CollisionSystem;
import engine.utils.Point;
import java.util.Set;

/** Utility class for handling various collision detection things. */
public class CollisionUtils {

  /**
   * Checks whether an entity at a given position overlaps another solid entity, respecting the
   * player collision policy.
   *
   * @param entity the entity whose collider is checked
   * @param newPos the position to set the collider to for the check
   * @return true if colliding with any other solid colliders, false otherwise
   */
  public static boolean isCollidingWithOtherSolids(Entity entity, Point newPos) {
    Collider collider = entity.fetch(CollideComponent.class).orElseThrow().collider();
    boolean ignorePlayers =
        !CollisionSystem.ALLOW_PLAYER_COLLISIONS && entity.isPresent(PlayerComponent.class);
    Point oldPos = collider.position();
    collider.position(newPos);

    boolean colliding =
        Game.levelEntities(Set.of(CollideComponent.class))
            .anyMatch(
                other -> {
                  if (ignorePlayers && other.isPresent(PlayerComponent.class)) return false;
                  CollideComponent ccOther = other.fetch(CollideComponent.class).orElseThrow();
                  if (!ccOther.isSolid()) return false;

                  Collider colliderOther = ccOther.collider();
                  if (collider == colliderOther) return false; // Don't check against itself
                  return collider.collide(colliderOther);
                });

    collider.position(oldPos);
    return colliding;
  }
}
