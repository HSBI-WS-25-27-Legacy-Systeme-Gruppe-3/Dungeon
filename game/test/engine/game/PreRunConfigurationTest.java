package engine.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verifyNoInteractions;

import engine.Game;
import engine.configuration.Configuration;
import engine.utils.IVoidFunction;
import engine.utils.components.path.IPath;
import feature.entities.CharacterClass;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class PreRunConfigurationTest {

  @Test
  void networkServerMaximumPlayersRejectsInvalidValues() {
    // Act & Assert
    assertThrows(
        IllegalArgumentException.class, () -> PreRunConfiguration.networkServerMaximumPlayers(0));

    assertThrows(
        IllegalArgumentException.class, () -> PreRunConfiguration.networkServerMaximumPlayers(-1));
  }

  @Test
  void networkServerMaximumPlayersAcceptsValidValues() {
    // Arrange
    int originalValue = PreRunConfiguration.networkServerMaximumPlayers();

    try {
      // Act
      PreRunConfiguration.networkServerMaximumPlayers(1);

      // Assert
      assertEquals(1, PreRunConfiguration.networkServerMaximumPlayers());

      // Act
      PreRunConfiguration.networkServerMaximumPlayers(10);

      // Assert
      assertEquals(10, PreRunConfiguration.networkServerMaximumPlayers());

    } finally {
      // Ursprünglichen Wert wiederherstellen
      PreRunConfiguration.networkServerMaximumPlayers(originalValue);
    }
  }

  @Test
  void usernameRejectsNullAndBlankValues() {
    // Act & Assert
    assertThrows(IllegalArgumentException.class, () -> PreRunConfiguration.username(null));

    assertThrows(IllegalArgumentException.class, () -> PreRunConfiguration.username(""));

    assertThrows(IllegalArgumentException.class, () -> PreRunConfiguration.username("   "));
  }

  @Test
  void usernameRejectsUnderscores() {
    // Act & Assert
    assertThrows(IllegalArgumentException.class, () -> PreRunConfiguration.username("Player_1"));

    assertThrows(IllegalArgumentException.class, () -> PreRunConfiguration.username("_Player"));

    assertThrows(IllegalArgumentException.class, () -> PreRunConfiguration.username("Player_"));
  }

  @Test
  void usernameAcceptsValidValue() {
    // Arrange
    String originalUsername = PreRunConfiguration.username();

    try {
      // Act
      PreRunConfiguration.username("Player123");

      // Assert
      assertEquals("Player123", PreRunConfiguration.username());

    } finally {
      // Ursprünglichen Benutzernamen wiederherstellen
      PreRunConfiguration.username(originalUsername);
    }
  }

  @Test
  void networkServerAddressTrimsWhitespace() {
    // Arrange
    String originalAddress = PreRunConfiguration.networkServerAddress();

    try {
      // Act
      PreRunConfiguration.networkServerAddress("  localhost  ");

      // Assert
      assertEquals("localhost", PreRunConfiguration.networkServerAddress());

      assertTrue(PreRunConfiguration.hasNetworkServerAddress());

    } finally {
      // Ursprüngliche Adresse wiederherstellen
      PreRunConfiguration.networkServerAddress(originalAddress);
    }
  }

  @Test
  void networkServerAddressHandlesEmptyValues() {
    // Arrange
    String originalAddress = PreRunConfiguration.networkServerAddress();

    try {
      // Act
      PreRunConfiguration.networkServerAddress("   ");

      // Assert
      assertEquals("", PreRunConfiguration.networkServerAddress());
      assertFalse(PreRunConfiguration.hasNetworkServerAddress());

      // Act
      PreRunConfiguration.networkServerAddress(null);

      // Assert
      assertEquals("", PreRunConfiguration.networkServerAddress());
      assertFalse(PreRunConfiguration.hasNetworkServerAddress());

    } finally {
      // Ursprüngliche Adresse wiederherstellen
      PreRunConfiguration.networkServerAddress(originalAddress);
    }
  }

  @Test
  void multiplayerFallbackClassesKeepAssignmentOrderAndAreIsolatedFromCallers() {
    List<CharacterClass> previous = PreRunConfiguration.multiplayerCharacterClasses();
    CharacterClass[] preference = {CharacterClass.HUNTER, CharacterClass.WIZARD};

    try {
      PreRunConfiguration.multiplayerCharacterClasses(CharacterClass.WIZARD, CharacterClass.HUNTER);
      assertEquals(
          List.of(CharacterClass.WIZARD, CharacterClass.HUNTER),
          PreRunConfiguration.multiplayerCharacterClasses());

      PreRunConfiguration.multiplayerCharacterClasses(preference);
      preference[0] = CharacterClass.WIZARD;
      List<CharacterClass> configured = PreRunConfiguration.multiplayerCharacterClasses();

      assertEquals(List.of(CharacterClass.HUNTER, CharacterClass.WIZARD), configured);
      assertThrows(UnsupportedOperationException.class, () -> configured.removeFirst());
      assertEquals(
          List.of(CharacterClass.HUNTER, CharacterClass.WIZARD),
          PreRunConfiguration.multiplayerCharacterClasses());
    } finally {
      PreRunConfiguration.multiplayerCharacterClasses(previous.toArray(CharacterClass[]::new));
    }
  }

  @Test
  void invalidFallbackClassesLeaveExistingAssignmentOrderIntact() {
    List<CharacterClass> previous = PreRunConfiguration.multiplayerCharacterClasses();
    List<CharacterClass> valid = List.of(CharacterClass.HUNTER, CharacterClass.WIZARD);

    try {
      PreRunConfiguration.multiplayerCharacterClasses(CharacterClass.HUNTER, CharacterClass.WIZARD);

      assertThrows(
          IllegalArgumentException.class,
          () -> PreRunConfiguration.multiplayerCharacterClasses(new CharacterClass[0]));
      assertEquals(valid, PreRunConfiguration.multiplayerCharacterClasses());
      assertThrows(
          IllegalArgumentException.class,
          () -> PreRunConfiguration.multiplayerCharacterClasses((CharacterClass[]) null));
      assertEquals(valid, PreRunConfiguration.multiplayerCharacterClasses());
    } finally {
      PreRunConfiguration.multiplayerCharacterClasses(previous.toArray(CharacterClass[]::new));
    }
  }

  @Test
  void loadConfigForwardsKeyboardClassesAndPropagatesReadFailure() {
    IPath path = mock(IPath.class);
    IOException readFailure = new IOException("unreadable configuration");

    try (MockedStatic<Configuration> configuration = mockStatic(Configuration.class)) {
      configuration
          .when(
              () ->
                  Configuration.loadAndGetConfiguration(
                      path, PreRunConfigurationTest.class, Game.class))
          .thenThrow(readFailure);

      IOException error =
          assertThrows(
              IOException.class,
              () ->
                  PreRunConfiguration.loadConfig(path, PreRunConfigurationTest.class, Game.class));

      assertSame(readFailure, error);
      configuration.verify(
          () ->
              Configuration.loadAndGetConfiguration(
                  path, PreRunConfigurationTest.class, Game.class));
    }
  }

  @Test
  void switchingFromServerToClientClearsCharacterRequestAndAppliesClientOptions() {
    boolean previousMultiplayer = PreRunConfiguration.multiplayerEnabled();
    boolean previousServerRole = PreRunConfiguration.isNetworkServer();
    int previousPort = PreRunConfiguration.networkPort();
    int previousMaximumPlayers = PreRunConfiguration.networkServerMaximumPlayers();
    Optional<CharacterClass> previousRequest = PreRunConfiguration.multiplayerCharacterClass();
    List<CharacterClass> previousFallbacks = PreRunConfiguration.multiplayerCharacterClasses();
    int previousFrameRate = PreRunConfiguration.frameRate();
    boolean previousAudio = PreRunConfiguration.disableAudio();
    IVoidFunction previousSetup = PreRunConfiguration.userOnSetup();
    IVoidFunction previousFrame = PreRunConfiguration.userOnFrame();
    IVoidFunction serverSetup = mock(IVoidFunction.class);
    IVoidFunction clientSetup = mock(IVoidFunction.class);
    ServerStarter server =
        ServerStarter.builder(serverSetup)
            .characterClasses(CharacterClass.HUNTER, CharacterClass.WIZARD)
            .disableAudio(true)
            .frameRate(30)
            .build();
    ClientStarter client =
        ClientStarter.builder(clientSetup).port(8866).disableAudio(false).frameRate(120).build();

    try {
      PreRunConfiguration.isNetworkServer(false);
      PreRunConfiguration.frameRate(45);
      PreRunConfiguration.multiplayerCharacterClass(CharacterClass.HUNTER);
      server.apply();

      assertTrue(PreRunConfiguration.multiplayerEnabled());
      assertFalse(Game.isMultiplayerClient());
      assertTrue(PreRunConfiguration.isNetworkServer());
      assertTrue(PreRunConfiguration.disableAudio());
      assertEquals(30, PreRunConfiguration.frameRate());
      assertSame(serverSetup, PreRunConfiguration.userOnSetup());

      assertEquals(
          Optional.of(CharacterClass.HUNTER), PreRunConfiguration.multiplayerCharacterClass());
      client.apply();

      assertTrue(Game.isMultiplayerClient());
      assertEquals(8866, PreRunConfiguration.networkPort());
      assertTrue(PreRunConfiguration.multiplayerCharacterClass().isEmpty());
      assertEquals(
          List.of(CharacterClass.HUNTER, CharacterClass.WIZARD),
          PreRunConfiguration.multiplayerCharacterClasses());
      assertFalse(PreRunConfiguration.disableAudio());
      assertEquals(120, PreRunConfiguration.frameRate());
      assertSame(clientSetup, PreRunConfiguration.userOnSetup());
      verifyNoInteractions(serverSetup, clientSetup);
    } finally {
      PreRunConfiguration.multiplayerEnabled(previousMultiplayer);
      PreRunConfiguration.isNetworkServer(previousServerRole);
      PreRunConfiguration.networkPort(previousPort);
      PreRunConfiguration.networkServerMaximumPlayers(previousMaximumPlayers);
      PreRunConfiguration.multiplayerCharacterClass(previousRequest.orElse(null));
      PreRunConfiguration.multiplayerCharacterClasses(
          previousFallbacks.toArray(CharacterClass[]::new));
      PreRunConfiguration.frameRate(previousFrameRate);
      PreRunConfiguration.disableAudio(previousAudio);
      PreRunConfiguration.userOnSetup(previousSetup);
      PreRunConfiguration.userOnFrame(previousFrame);
    }
  }
}
