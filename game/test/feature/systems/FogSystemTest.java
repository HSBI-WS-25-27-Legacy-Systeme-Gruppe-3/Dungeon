package feature.systems;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import engine.Entity;
import engine.Game;
import engine.components.PlayerComponent;
import engine.components.PositionComponent;
import engine.level.DungeonLevel;
import engine.level.elements.ILevel;
import engine.level.utils.DesignLabel;
import engine.level.utils.LevelElement;
import engine.resources.Res;
import engine.resources.Resources;
import engine.utils.Point;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** Tests for the {@link FogSystem} constructor that takes a level handle. */
class FogSystemTest {

  private static final LevelElement W = LevelElement.WALL;
  private static final LevelElement F = LevelElement.FLOOR;

  private DungeonLevel level;

  /** Creates a small level with a wall between the player and the tiles behind it. */
  @BeforeEach
  void setup() {
    // Player at (1, 1), wall at (3, 1), floor behind the wall at (4..6, 1)
    level =
        new DungeonLevel(
            new LevelElement[][] {
              {W, W, W, W, W, W, W},
              {F, F, F, W, F, F, F},
              {W, W, W, W, W, W, W}
            },
            DesignLabel.DEFAULT);
    // LevelUtils.tilesInRange still reads the global level, so it has to be set as well
    Resources.insert(ILevel.class, level);

    Entity player = new Entity();
    player.add(new PlayerComponent());
    player.add(new PositionComponent(new Point(1, 1)));
    Game.add(player);
  }

  /** Removes all entities, the level and all systems. */
  @AfterEach
  void cleanup() {
    Game.removeAllEntities();
    Resources.remove(ILevel.class);
    Game.removeAllSystems();
  }

  /** The handle passed to the constructor is used to look up the tiles. */
  @Test
  @SuppressWarnings("unchecked")
  void executeUsesInjectedLevelHandle() {
    Res<ILevel> handle = Mockito.mock(Res.class);
    Mockito.when(handle.get()).thenReturn(Optional.of(level));

    new FogSystem(handle).execute();

    Mockito.verify(handle, Mockito.atLeastOnce()).get();
  }

  /** With the injected handle the player tile stays visible and tiles behind the wall get dark. */
  @Test
  void executeDarkensTilesBehindWall() {
    new FogSystem(Res.of(level)).execute();

    assertEquals(-1, level.tileAt(new Point(1, 1)).orElseThrow().tintColor());
    assertNotEquals(-1, level.tileAt(new Point(5, 1)).orElseThrow().tintColor());
  }
}
