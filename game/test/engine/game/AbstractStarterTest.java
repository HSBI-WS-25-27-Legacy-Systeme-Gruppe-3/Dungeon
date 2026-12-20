package engine.game;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import engine.Game;
import engine.level.DungeonLevel;
import engine.level.loader.DungeonLoader;
import engine.network.SnapshotTranslator;
import engine.network.config.EntitySpawnStrategy;
import engine.network.config.NetworkConfig;
import engine.utils.IVoidFunction;
import engine.utils.Tuple;
import engine.utils.components.path.IPath;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class AbstractStarterTest {

  @Test
  void portRejectsZero() {
    // Arrange
    ServerStarter.Builder builder = ServerStarter.builder(() -> {});

    // Act & Assert
    assertThrows(IllegalArgumentException.class, () -> builder.port(0));
  }

  @Test
  void portRejectsValuesAbove65535() {
    // Arrange
    ServerStarter.Builder builder = ServerStarter.builder(() -> {});

    // Act & Assert
    assertThrows(IllegalArgumentException.class, () -> builder.port(65536));
  }

  @Test
  void portAcceptsValidBoundaryValues() {
    // Arrange
    ServerStarter.Builder builder = ServerStarter.builder(() -> {});

    // Act & Assert
    assertDoesNotThrow(() -> builder.port(1));
    assertDoesNotThrow(() -> builder.port(65535));
  }

  @Test
  void frameRateRejectsZeroAndNegativeValues() {
    // Arrange
    ServerStarter.Builder builder = ServerStarter.builder(() -> {});

    // Act & Assert
    assertThrows(IllegalArgumentException.class, () -> builder.frameRate(0));

    assertThrows(IllegalArgumentException.class, () -> builder.frameRate(-1));
  }

  @Test
  void frameRateAcceptsPositiveValues() {
    // Arrange
    ServerStarter.Builder builder = ServerStarter.builder(() -> {});

    // Act & Assert
    assertDoesNotThrow(() -> builder.frameRate(1));
    assertDoesNotThrow(() -> builder.frameRate(60));
    assertDoesNotThrow(() -> builder.frameRate(144));
  }

  @Test
  void builderRejectsNullSetupCallback() {
    // Act & Assert
    assertThrows(NullPointerException.class, () -> ServerStarter.builder(null));
  }

  @Test
  void onConfigureRejectsNull() {
    // Arrange
    ServerStarter.Builder builder = ServerStarter.builder(() -> {});

    // Act & Assert
    assertThrows(NullPointerException.class, () -> builder.onConfigure(null));
  }

  @Test
  void builtStarterIsNotAffectedByLaterBuilderChanges() {
    // Arrange
    ServerStarter.Builder builder = ServerStarter.builder(() -> {}).port(7777);

    ServerStarter starter = builder.build();

    // Act
    builder.port(8888);

    // Assert
    assertEquals(7777, starter.port);
  }

  @Test
  void sharedSetupConfiguresBeforeRegisteringBuiltLevelsAndDefersSetup() {
    List<String> events = new ArrayList<>();
    IVoidFunction onSetup = mock(IVoidFunction.class);
    Tuple<String, Class<? extends DungeonLevel>> first = new Tuple<>("first", DungeonLevel.class);
    Tuple<String, Class<? extends DungeonLevel>> second = new Tuple<>("second", DungeonLevel.class);
    ServerStarter.Builder builder =
        ServerStarter.builder(onSetup)
            .onConfigure(() -> events.add("configure"))
            .levels(first)
            .levels(second);
    ServerStarter starter = builder.build();
    builder.levels(new Tuple<>("later", DungeonLevel.class));

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<DungeonLoader> loader = mockStatic(DungeonLoader.class)) {
      loader
          .when(() -> DungeonLoader.addLevel(first))
          .thenAnswer(
              _ -> {
                events.add("first");
                return null;
              });
      loader
          .when(() -> DungeonLoader.addLevel(second))
          .thenAnswer(
              _ -> {
                events.add("second");
                return null;
              });

      starter.applyShared();

      assertEquals(List.of("configure", "first", "second"), events);
      loader.verify(() -> DungeonLoader.addLevel(first));
      loader.verify(() -> DungeonLoader.addLevel(second));
      loader.verifyNoMoreInteractions();
      game.verify(() -> Game.userOnSetup(onSetup));
      verifyNoInteractions(onSetup);

      // Hosted startup can also invoke this callback through the starter itself.
      starter.onSetup().execute();

      verify(onSetup).execute();
    }
  }

  @Test
  void sharedSetupAppliesConfiguredOptionsAndNetworkStrategies() {
    IPath config = mock(IPath.class);
    SnapshotTranslator translator = mock(SnapshotTranslator.class);
    EntitySpawnStrategy strategy = mock(EntitySpawnStrategy.class);
    ServerStarter starter =
        ServerStarter.builder(() -> {})
            .config(config, AbstractStarterTest.class, DungeonLevel.class)
            .disableAudio(true)
            .frameRate(120)
            .snapshotTranslator(translator)
            .entitySpawnStrategy(strategy)
            .build();
    SnapshotTranslator previousTranslator = NetworkConfig.SNAPSHOT_TRANSLATOR;
    EntitySpawnStrategy previousStrategy = NetworkConfig.ENTITY_SPAWN_STRATEGY;

    try (MockedStatic<Game> game = mockStatic(Game.class);
        var _ = mockStatic(DungeonLoader.class)) {
      starter.applyShared();

      game.verify(() -> Game.loadConfig(config, AbstractStarterTest.class, DungeonLevel.class));
      game.verify(() -> Game.disableAudio(true));
      game.verify(() -> Game.frameRate(120));
      assertSame(translator, NetworkConfig.SNAPSHOT_TRANSLATOR);
      assertSame(strategy, NetworkConfig.ENTITY_SPAWN_STRATEGY);
    } finally {
      NetworkConfig.SNAPSHOT_TRANSLATOR = previousTranslator;
      NetworkConfig.ENTITY_SPAWN_STRATEGY = previousStrategy;
    }
  }

  @Test
  void sharedSetupUsesDefaultsWithoutReplacingNetworkStrategies() {
    IVoidFunction onSetup = mock(IVoidFunction.class);
    ServerStarter starter = ServerStarter.builder(onSetup).build();
    SnapshotTranslator previousTranslator = NetworkConfig.SNAPSHOT_TRANSLATOR;
    EntitySpawnStrategy previousStrategy = NetworkConfig.ENTITY_SPAWN_STRATEGY;

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<DungeonLoader> loader = mockStatic(DungeonLoader.class)) {
      starter.applyShared();

      game.verify(() -> Game.disableAudio(false));
      game.verify(() -> Game.frameRate(60));
      game.verify(() -> Game.userOnSetup(onSetup));
      game.verifyNoMoreInteractions();
      loader.verifyNoInteractions();
      assertSame(previousTranslator, NetworkConfig.SNAPSHOT_TRANSLATOR);
      assertSame(previousStrategy, NetworkConfig.ENTITY_SPAWN_STRATEGY);
    } finally {
      NetworkConfig.SNAPSHOT_TRANSLATOR = previousTranslator;
      NetworkConfig.ENTITY_SPAWN_STRATEGY = previousStrategy;
    }
  }

  @Test
  void sharedSetupReportsConfigLoadFailureAndSkipsRemainingConfiguration() {
    IPath config = mock(IPath.class);
    when(config.pathString()).thenReturn("settings/test.json");
    IOException failure = new IOException("unreadable configuration");
    IVoidFunction onSetup = mock(IVoidFunction.class);
    ServerStarter starter = ServerStarter.builder(onSetup).config(config).build();

    try (MockedStatic<Game> game = mockStatic(Game.class);
        var _ = mockStatic(DungeonLoader.class)) {
      game.when(() -> Game.loadConfig(config)).thenThrow(failure);

      IllegalStateException error = assertThrows(IllegalStateException.class, starter::applyShared);

      assertSame(failure, error.getCause());
      assertTrue(error.getMessage().contains("settings/test.json"));
      game.verify(() -> Game.loadConfig(config));
      game.verifyNoMoreInteractions();
      verifyNoInteractions(onSetup);
    }
  }
}
