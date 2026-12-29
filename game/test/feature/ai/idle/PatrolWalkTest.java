package feature.ai.idle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.badlogic.gdx.ai.pfa.GraphPath;
import engine.Entity;
import engine.Game;
import engine.components.PositionComponent;
import engine.level.Tile;
import engine.level.utils.LevelUtils;
import engine.utils.Point;
import feature.ai.AIUtils;
import feature.ai.idle.PatrolWalk.MODE;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;

/** Regression tests for checkpoint selection and traversal in {@link PatrolWalk}. */
class PatrolWalkTest {
  private static final Point START = new Point(0, 0);
  private static final Point A = new Point(1, 0);
  private static final Point B = new Point(2, 0);
  private static final Point C = new Point(3, 0);
  private static final float RADIUS = 4f;

  @ParameterizedTest
  @ValueSource(ints = {2, 3})
  void loopUsesBothTilesWhenAtLeastTwoCheckpointsAreRequested(int requested) {
    List<Point> targets = patrol(MODE.LOOP, requested, A, B);

    assertEquals(Set.of(A, B), new HashSet<>(targets.subList(0, 2)));
    assertEquals(targets.get(0), targets.get(2));
  }

  @Test
  void backAndForthKeepsOneRequestedCheckpointEvenWithMoreTilesAvailable() {
    List<Point> targets = patrol(MODE.BACK_AND_FORTH, 1, A, B);

    assertTrue(Set.of(A, B).contains(targets.get(0)));
    assertEquals(1, new HashSet<>(targets).size());
  }

  @Test
  void backAndForthKeepsTheOnlyAvailableTile() {
    List<Point> targets = patrol(MODE.BACK_AND_FORTH, 3, A);

    assertEquals(Set.of(A), new HashSet<>(targets));
  }

  @Test
  void loopUsesOnlyTheRequestedNumberOfDistinctCheckpoints() {
    List<Point> targets = patrol(MODE.LOOP, 2, A, B, C);

    assertNotEquals(targets.get(0), targets.get(1));
    assertEquals(targets.get(0), targets.get(2));
    assertTrue(Set.of(A, B, C).containsAll(targets));
  }

  @Test
  void backAndForthReversesAtBothEndsOfThePatrol() {
    List<Point> targets = patrol(MODE.BACK_AND_FORTH, 3, A, B, C);

    assertEquals(Set.of(A, B, C), new HashSet<>(targets));
    assertEquals(targets.get(0), targets.get(2));
    assertEquals(targets.get(0), targets.get(4));
    assertNotEquals(targets.get(1), targets.get(3));
  }

  @Test
  void noAccessibleTilesMeansNoPathRequest() {
    assertTrue(patrol(MODE.LOOP, 2).isEmpty());
  }

  /**
   * Records path destinations, treating each path as finished on the next tick.
   *
   * @param mode order in which the patrol visits checkpoints
   * @param requested number of checkpoints requested for the patrol
   * @param positions positions of the accessible tiles
   * @return the first five destinations requested within 20 ticks, or an empty list if no tiles are
   *     accessible
   */
  private static List<Point> patrol(MODE mode, int requested, Point... positions) {
    Entity entity = new Entity();
    entity.add(new PositionComponent(START));
    Tile startTile = mock(Tile.class);
    List<Tile> tiles = new ArrayList<>();
    for (Point position : positions) {
      Tile tile = mock(Tile.class);
      when(tile.position()).thenReturn(position);
      tiles.add(tile);
    }

    List<Point> targets = new ArrayList<>();
    GraphPath<Tile> path = new DefaultGraphPath<>();
    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<LevelUtils> levels = mockStatic(LevelUtils.class);
        MockedStatic<AIUtils> movement = mockStatic(AIUtils.class)) {
      game.when(Game::frameRate).thenReturn(60);
      game.when(() -> Game.tileAt(START)).thenReturn(Optional.of(startTile));
      levels
          .when(() -> LevelUtils.accessibleTilesInRange(START, RADIUS))
          .thenReturn(guardedTiles(tiles));
      levels
          .when(() -> LevelUtils.calculatePath(eq(START), any(Point.class)))
          .thenAnswer(
              call -> {
                targets.add(call.getArgument(1, Point.class));
                return path;
              });
      movement.when(() -> AIUtils.pathFinished(entity, path)).thenReturn(true);

      PatrolWalk walk = new PatrolWalk(RADIUS, requested, 0, mode);
      for (int tick = 0; tick < 20 && targets.size() < 5; tick++) {
        walk.accept(entity);
      }
    }
    if (positions.length > 0) {
      assertEquals(5, targets.size(), "Patrol did not keep requesting paths");
    }
    return targets;
  }

  // Stop the original infinite loop synchronously, even if it ignores thread interruption.
  private static List<Tile> guardedTiles(List<Tile> tiles) {
    return new AbstractList<>() {
      private int reads;

      @Override
      public Tile get(int index) {
        reads++;
        if (reads > 1000) {
          throw new AssertionError("Checkpoint selection did not terminate");
        }
        return tiles.get(index);
      }

      @Override
      public int size() {
        return tiles.size();
      }
    };
  }
}
