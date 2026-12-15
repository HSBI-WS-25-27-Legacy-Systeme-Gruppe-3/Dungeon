package feature.ai.fight;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.badlogic.gdx.ai.pfa.GraphPath;
import engine.Entity;
import engine.Game;
import engine.level.Tile;
import engine.level.utils.LevelUtils;
import engine.utils.Point;
import feature.ai.AIUtils;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** Regression tests for escape path selection in ranged combat AI. */
public class AIRangeBehaviourTest {

  /** Verifies that an unreachable target does not prevent further path searches. */
  @Test
  void skipsUnreachableEscapeTarget() {
    verifyEscapePath(false, true);
  }

  /** Verifies that the fallback is used if no safe target is reachable. */
  @Test
  void usesFallbackWhenAllEscapeTargetsAreUnreachable() {
    verifyEscapePath(false, false);
  }

  /** Verifies that the first reachable target is used immediately. */
  @Test
  void usesFirstReachableEscapeTarget() {
    verifyEscapePath(true, true);
  }

  private void verifyEscapePath(boolean firstReachable, boolean secondReachable) {

    Entity player = new Entity();
    Entity enemy = new Entity();

    Point playerPosition = new Point(0, 0);
    Point enemyPosition = new Point(1, 0);

    Point firstPosition = new Point(3, 0);
    Point secondPosition = new Point(4, 0);

    Tile firstTile = mock(Tile.class);
    Tile secondTile = mock(Tile.class);
    Tile startTile = mock(Tile.class);
    Tile fallbackTile = mock(Tile.class);

    when(firstTile.position()).thenReturn(firstPosition);
    when(secondTile.position()).thenReturn(secondPosition);

    GraphPath<Tile> emptyPath = new DefaultGraphPath<>();

    GraphPath<Tile> firstPath = new DefaultGraphPath<>();
    firstPath.add(startTile);
    firstPath.add(firstTile);

    GraphPath<Tile> secondPath = new DefaultGraphPath<>();
    secondPath.add(startTile);
    secondPath.add(secondTile);

    GraphPath<Tile> fallbackPath = new DefaultGraphPath<>();
    fallbackPath.add(startTile);
    fallbackPath.add(fallbackTile);

    AIRangeBehaviour behaviour = new AIRangeBehaviour(6f, 2f, null);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<LevelUtils> levels = mockStatic(LevelUtils.class);
        MockedStatic<AIUtils> ai = mockStatic(AIUtils.class)) {

      game.when(Game::player).thenReturn(Optional.of(player));

      game.when(() -> Game.positionOf(player)).thenReturn(Optional.of(playerPosition));

      game.when(() -> Game.positionOf(enemy)).thenReturn(Optional.of(enemyPosition));

      levels.when(() -> LevelUtils.playerInRange(enemy, 2f)).thenReturn(true);

      levels
          .when(() -> LevelUtils.accessibleTilesInRange(enemyPosition, 4f))
          .thenReturn(List.of(firstTile, secondTile));

      levels
          .when(() -> LevelUtils.calculatePath(enemyPosition, firstPosition))
          .thenReturn(firstReachable ? firstPath : emptyPath);

      levels
          .when(() -> LevelUtils.calculatePath(enemyPosition, secondPosition))
          .thenReturn(secondReachable ? secondPath : emptyPath);

      levels
          .when(() -> LevelUtils.calculatePathToRandomTileInRange(enemy, 12f))
          .thenReturn(fallbackPath);

      behaviour.accept(enemy);

      if (firstReachable) {
        ai.verify(() -> AIUtils.followPath(enemy, firstPath));

        levels.verify(() -> LevelUtils.calculatePath(enemyPosition, secondPosition), never());
      } else if (secondReachable) {
        ai.verify(() -> AIUtils.followPath(enemy, secondPath));
      } else {
        ai.verify(() -> AIUtils.followPath(enemy, fallbackPath));
      }

      if (firstReachable || secondReachable) {
        levels.verify(() -> LevelUtils.calculatePathToRandomTileInRange(enemy, 12f), never());
      } else {
        levels.verify(() -> LevelUtils.calculatePathToRandomTileInRange(enemy, 12f));
      }
    }
  }
}
