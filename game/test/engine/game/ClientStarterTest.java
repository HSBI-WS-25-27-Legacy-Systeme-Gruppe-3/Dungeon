package engine.game;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import engine.Game;
import engine.network.SnapshotTranslator;
import engine.network.config.EntitySpawnStrategy;
import engine.utils.IVoidFunction;
import engine.utils.components.path.IPath;
import feature.entities.CharacterClass;
import java.lang.reflect.Field;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

class ClientStarterTest {

  @Test
  void initLocalizationRejectsNull() {
    // Arrange
    ClientStarter.Builder builder = ClientStarter.builder(() -> {
    });

    // Act & Assert
    assertThrows(NullPointerException.class, () -> builder.initLocalization(null));
  }

  @Test
  void registerSettingsRejectsNull() {
    // Arrange
    ClientStarter.Builder builder = ClientStarter.builder(() -> {
    });

    // Act & Assert
    assertThrows(NullPointerException.class, () -> builder.registerSettings(null));
  }

  @Test
  void clientInheritsServerConfiguration() throws Exception {
    // Arrange
    IPath configFile = mock(IPath.class);
    SnapshotTranslator snapshotTranslator = mock(SnapshotTranslator.class);
    EntitySpawnStrategy entitySpawnStrategy = mock(EntitySpawnStrategy.class);

    ServerStarter server = ServerStarter.builder(() -> {
    })
        .config(configFile, ClientStarterTest.class)
        .snapshotTranslator(snapshotTranslator)
        .entitySpawnStrategy(entitySpawnStrategy)
        .build();

    // Act
    ClientStarter client = ClientStarter.builder(server, () -> {
    }).build();

    // Assert
    Field configField = AbstractStarter.class.getDeclaredField("configFile");
    configField.setAccessible(true);
    assertSame(configFile, configField.get(client));

    Field translatorField = AbstractStarter.class.getDeclaredField("snapshotTranslator");
    translatorField.setAccessible(true);
    assertSame(snapshotTranslator, translatorField.get(client));

    Field strategyField = AbstractStarter.class.getDeclaredField("entitySpawnStrategy");
    strategyField.setAccessible(true);
    assertSame(entitySpawnStrategy, strategyField.get(client));

    Field keyboardField = AbstractStarter.class.getDeclaredField("keyboardConfigClasses");
    keyboardField.setAccessible(true);
    assertArrayEquals(
        new Class<?>[] { ClientStarterTest.class },
        (Class<?>[]) keyboardField.get(client));
    assertNotSame(keyboardField.get(server), keyboardField.get(client));
  }

  @Test
  void applyEstablishesClientRoleBeforeRunningConfiguredHooksInOrder() {
    IVoidFunction initializeLocalization = mock(IVoidFunction.class);
    IVoidFunction registerSettings = mock(IVoidFunction.class);
    IVoidFunction configure = mock(IVoidFunction.class);
    IVoidFunction setup = mock(IVoidFunction.class);
    ClientStarter starter =
        ClientStarter.builder(setup)
            .port(8866)
            .initLocalization(
                () -> {
                  assertTrue(PreRunConfiguration.multiplayerEnabled());
                  assertFalse(PreRunConfiguration.isNetworkServer());
                  assertEquals(8866, PreRunConfiguration.networkPort());
                  assertTrue(PreRunConfiguration.multiplayerCharacterClass().isEmpty());
                  initializeLocalization.execute();
                })
            .registerSettings(registerSettings)
            .onConfigure(configure)
            .build();

    withServerConfiguration(
        () -> {
          try (MockedStatic<Game> game = mockStatic(Game.class)) {
            starter.apply();

            InOrder hooks = inOrder(initializeLocalization, registerSettings, configure);
            hooks.verify(initializeLocalization).execute();
            hooks.verify(registerSettings).execute();
            hooks.verify(configure).execute();
            verifyNoMoreInteractions(initializeLocalization, registerSettings, configure);
            game.verify(() -> Game.disableAudio(false));
            game.verify(() -> Game.frameRate(60));
            game.verify(() -> Game.userOnSetup(setup));
            game.verifyNoMoreInteractions();
            verifyNoInteractions(setup);
          }
        });
  }

  @Test
  void localizationFailurePreventsSettingsAndSharedConfiguration() {
    IllegalStateException failure = new IllegalStateException("localization unavailable");
    IVoidFunction registerSettings = mock(IVoidFunction.class);
    IVoidFunction configure = mock(IVoidFunction.class);
    IVoidFunction setup = mock(IVoidFunction.class);
    ClientStarter starter =
        ClientStarter.builder(setup)
            .initLocalization(
                () -> {
                  throw failure;
                })
            .registerSettings(registerSettings)
            .onConfigure(configure)
            .build();

    withServerConfiguration(
        () -> {
          try (MockedStatic<Game> game = mockStatic(Game.class)) {
            assertSame(failure, assertThrows(IllegalStateException.class, starter::apply));

            verifyNoInteractions(registerSettings, configure, setup);
            game.verifyNoInteractions();
          }
        });
  }

  private static void withServerConfiguration(Runnable test) {
    boolean previousMultiplayer = PreRunConfiguration.multiplayerEnabled();
    boolean previousServerRole = PreRunConfiguration.isNetworkServer();
    int previousPort = PreRunConfiguration.networkPort();
    CharacterClass previousCharacter = PreRunConfiguration.multiplayerCharacterClass().orElse(null);

    try {
      PreRunConfiguration.multiplayerEnabled(false);
      PreRunConfiguration.isNetworkServer(true);
      PreRunConfiguration.networkPort(7755);
      PreRunConfiguration.multiplayerCharacterClass(CharacterClass.HUNTER);
      test.run();
    } finally {
      PreRunConfiguration.multiplayerEnabled(previousMultiplayer);
      PreRunConfiguration.isNetworkServer(previousServerRole);
      PreRunConfiguration.networkPort(previousPort);
      PreRunConfiguration.multiplayerCharacterClass(previousCharacter);
    }
  }
}
