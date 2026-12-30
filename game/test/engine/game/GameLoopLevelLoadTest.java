package engine.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Entity;
import engine.Game;
import engine.components.PlayerComponent;
import engine.components.PositionComponent;
import engine.level.DungeonLevel;
import engine.level.loader.parsers.V2FormatParser;
import engine.level.utils.DesignLabel;
import engine.systems.LevelSystem;
import engine.utils.Direction;
import engine.utils.Point;
import feature.components.DecoComponent;
import feature.entities.deco.Deco;
import feature.prefabs.PrefabInstance;
import feature.prefabs.PrefabSide;
import feature.prefabs.PrefabSpawner;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testingUtils.CleanGame;
import testingUtils.PreRunConfigurationReset;
import testingUtils.TestLevels;

/**
 * Characterization tests for the level change in singleplayer, see {@link GameLoop#onLevelLoad}.
 *
 * <p>The levels are loaded through a real {@link LevelSystem}, as in the game, and {@link Game} is
 * not mocked. So the tests stay valid when the level change is refactored.
 */
@CleanGame
public class GameLoopLevelLoadTest {

  private final PreRunConfigurationReset configuration = new PreRunConfigurationReset();
  private final LevelSystem levelSystem = new LevelSystem();
  private Entity player;
  private PositionComponent playerPosition;

  /** Starts a singleplayer game with a player in the first level. */
  @BeforeEach
  void setUp() {
    configuration.before(); // switches to singleplayer
    levelSystem.onLevelLoad(GameLoop.onLevelLoad);
    Game.add(levelSystem);
    TestLevels.load("empty_room");

    playerPosition = new PositionComponent(new Point(1.5f, 1.5f));
    player = new Entity("player");
    player.add(playerPosition);
    player.add(new PlayerComponent());
    Game.add(player);
  }

  /** Resets the global state that {@link CleanGame} does not reset. */
  @AfterEach
  void tearDown() {
    PrefabSpawner.clear(PrefabSide.SERVER);
    PrefabSpawner.clear(PrefabSide.CLIENT);
    configuration.after();
  }

  /**
   * Builds a level without a start tile.
   *
   * @return the level, not loaded yet, so that tests can still add content
   */
  private static DungeonLevel levelWithoutStartTile() {
    return new DungeonLevel(
        V2FormatParser.loadLevelLayout(List.of("FF", "FF")), DesignLabel.DEFAULT);
  }

  /** The entities of the old level are removed, only the player stays in the game. */
  @Test
  void onlyPlayerSurvivesLevelChange() {
    Game.add(new Entity("monster"));

    TestLevels.load("exit_room");

    assertEquals(List.of(player), Game.entities().toList());
  }

  /** The player is placed on the start tile of the new level and looks down. */
  @Test
  void playerIsPlacedOnStartTile() {
    playerPosition.viewDirection(Direction.LEFT);

    DungeonLevel newLevel = TestLevels.load("exit_room");

    assertEquals(newLevel.startTile(), newLevel.tileAtEntity(player));
    assertEquals(Direction.DOWN, playerPosition.viewDirection());
  }

  /** If the new level has no start tile, the player keeps the position from the old level. */
  @Test
  void playerKeepsPositionWithoutStartTile() {
    levelSystem.loadLevel(levelWithoutStartTile());

    assertEquals(new Point(1.5f, 1.5f), playerPosition.position());
  }

  /** The decorations of the new level are added to the game. */
  @Test
  void decorationsOfNewLevelAreAdded() {
    DungeonLevel newLevel = levelWithoutStartTile();
    newLevel.addDecoration(Deco.SoulweaverWorkbench, new Point(1, 0));

    levelSystem.loadLevel(newLevel);

    assertEquals(
        List.of(new DecoComponent(Deco.SoulweaverWorkbench)),
        Game.entities(Set.of(DecoComponent.class))
            .map(deco -> deco.fetch(DecoComponent.class).orElseThrow())
            .toList());
  }

  /** In singleplayer, both the server and the client prefabs of the new level are spawned. */
  @Test
  void serverAndClientPrefabsAreSpawned() {
    DungeonLevel newLevel = levelWithoutStartTile();
    newLevel.addPrefab(new PrefabInstance("wall", "invisible-wall", Map.of()));
    newLevel.addPrefab(new PrefabInstance("hider", "level-hider", Map.of()));

    levelSystem.loadLevel(newLevel);

    assertTrue(PrefabSpawner.isActive(newLevel, PrefabSide.SERVER, "wall", "invisible-wall"));
    assertTrue(PrefabSpawner.isActive(newLevel, PrefabSide.CLIENT, "hider", "level-hider"));
  }

  /** The callback of the game runs once, and the entities it adds stay in the new level. */
  @Test
  void userCallbackRunsOnceAndItsEntitiesStay() {
    List<Boolean> calls = new ArrayList<>();
    Entity chest = new Entity("chest");
    PreRunConfiguration.userOnLevelLoad(
        loaded -> {
          calls.add(loaded);
          Game.add(chest);
        });

    TestLevels.load("exit_room");

    assertEquals(List.of(true), calls);
    assertTrue(Game.entities().anyMatch(chest::equals));
  }
}
