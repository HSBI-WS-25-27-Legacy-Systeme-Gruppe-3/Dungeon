package feature.ai.fight;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.badlogic.gdx.ai.pfa.GraphPath;
import engine.Entity;
import engine.Game;
import engine.components.PositionComponent;
import engine.level.Tile;
import engine.level.utils.LevelUtils;
import engine.utils.Point;
import feature.ai.AIUtils;
import feature.skills.Skill;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

class AIRangeBehaviourCharacterizationTest {
  private static final float MIN_RANGE = 2f;
  private static final float MAX_RANGE = 5f;
  private static final Point PLAYER_POSITION = new Point(0, 0);

  private final Skill skill = mock(Skill.class);
  private final AIRangeBehaviour behaviour = new AIRangeBehaviour(MAX_RANGE, MIN_RANGE, skill);

  private MockedStatic<Game> game;
  private MockedStatic<LevelUtils> levels;
  private MockedStatic<AIUtils> movement;

  @BeforeEach
  void setUp() {
    game = mockStatic(Game.class);
    levels = mockStatic(LevelUtils.class);
    levels
        .when(() -> LevelUtils.playerInRange(Mockito.any(), Mockito.anyFloat()))
        .thenCallRealMethod();
    levels
        .when(() -> LevelUtils.entityInRange(Mockito.any(), Mockito.any(), Mockito.anyFloat()))
        .thenCallRealMethod();
    movement = mockStatic(AIUtils.class);
    game.when(Game::player).thenReturn(Optional.of(entityAt(PLAYER_POSITION)));
  }

  @AfterEach
  void tearDown() {
    movement.close();
    levels.close();
    game.close();
  }

  @Test
  void attacksInsideRange() {
    assertAttacksAt(3f);
  }

  @Test
  void attacksAtMaximumRange() {
    assertAttacksAt(MAX_RANGE);
  }

  @Test
  void approachesPlayerBeyondMaximumRange() {
    Entity enemy = entityAt(new Point(MAX_RANGE + 1f, 0));
    GraphPath<Tile> path = new DefaultGraphPath<>();
    levels.when(() -> LevelUtils.calculatePathToPlayer(enemy)).thenReturn(path);

    behaviour.accept(enemy);

    movement.verify(() -> AIUtils.followPath(enemy, path));
    verifyNoInteractions(skill);
  }

  @Test
  void retreatsBelowMinimumRange() {
    assertRetreatsAt(1f);
  }

  @Test
  void retreatsAtMinimumRange() {
    assertRetreatsAt(MIN_RANGE);
  }

  @Test
  void usesFallbackWhenNoSafeTileIsAvailable() {
    Point enemyPosition = new Point(1, 0);
    Entity enemy = fleeingEnemyAt(enemyPosition);
    GraphPath<Tile> fallback = new DefaultGraphPath<>();
    fallback.add(mock(Tile.class));
    levels
        .when(() -> LevelUtils.accessibleTilesInRange(enemyPosition, MAX_RANGE - MIN_RANGE))
        .thenReturn(List.of());
    levels
        .when(() -> LevelUtils.calculatePathToRandomTileInRange(enemy, 2f * MAX_RANGE))
        .thenReturn(fallback);

    behaviour.accept(enemy);

    movement.verify(() -> AIUtils.followPath(enemy, fallback));
    verifyNoInteractions(skill);
  }

  @Test
  void passesAnEmptyPathToMovementWhenNoEscapeIsReachable() {
    Point enemyPosition = new Point(1, 0);
    Entity enemy = fleeingEnemyAt(enemyPosition);
    Point safePosition = new Point(4, 0);
    Tile unreachableTile = mock(Tile.class);
    Mockito.when(unreachableTile.position()).thenReturn(safePosition);
    levels
        .when(() -> LevelUtils.accessibleTilesInRange(enemyPosition, MAX_RANGE - MIN_RANGE))
        .thenReturn(List.of(unreachableTile));
    levels
        .when(() -> LevelUtils.calculatePath(enemyPosition, safePosition))
        .thenReturn(new DefaultGraphPath<>());
    levels
        .when(() -> LevelUtils.calculatePathToRandomTileInRange(enemy, 2f * MAX_RANGE))
        .thenReturn(new DefaultGraphPath<>());

    behaviour.accept(enemy);

    movement.verify(
        () -> AIUtils.followPath(Mockito.eq(enemy), argThat(path -> path.getCount() == 0)));
    verifyNoInteractions(skill);
  }

  @Test
  void validatesConstructorRanges() {
    assertThrows(IllegalArgumentException.class, () -> new AIRangeBehaviour(5f, -1f, skill));
    assertThrows(IllegalArgumentException.class, () -> new AIRangeBehaviour(2f, 2f, skill));
    assertThrows(IllegalArgumentException.class, () -> new AIRangeBehaviour(1f, 2f, skill));
    assertDoesNotThrow(() -> new AIRangeBehaviour(5f, 0f, skill));
  }

  private void assertAttacksAt(float distance) {
    Entity enemy = entityAt(new Point(distance, 0));

    behaviour.accept(enemy);

    verify(skill).execute(enemy);
    movement.verifyNoInteractions();
  }

  private void assertRetreatsAt(float distance) {
    Point enemyPosition = new Point(distance, 0);
    Entity enemy = fleeingEnemyAt(enemyPosition);
    Point safePosition = new Point(4, 0);
    Tile safeTile = mock(Tile.class);
    Mockito.when(safeTile.position()).thenReturn(safePosition);
    GraphPath<Tile> path = new DefaultGraphPath<>();
    path.add(safeTile);
    levels
        .when(() -> LevelUtils.accessibleTilesInRange(enemyPosition, MAX_RANGE - MIN_RANGE))
        .thenReturn(List.of(safeTile));
    levels.when(() -> LevelUtils.calculatePath(enemyPosition, safePosition)).thenReturn(path);

    behaviour.accept(enemy);

    movement.verify(() -> AIUtils.followPath(enemy, path));
    verifyNoInteractions(skill);
  }

  private Entity fleeingEnemyAt(Point position) {
    Entity enemy = entityAt(position);
    Entity player = Game.player().orElseThrow();
    game.when(() -> Game.positionOf(player)).thenReturn(Optional.of(PLAYER_POSITION));
    game.when(() -> Game.positionOf(enemy)).thenReturn(Optional.of(position));
    return enemy;
  }

  private static Entity entityAt(Point position) {
    Entity entity = new Entity();
    entity.add(new PositionComponent(position));
    return entity;
  }
}
