package engine.network.server;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import engine.game.PreRunConfiguration;
import engine.network.NetworkUtils;
import engine.network.handler.INetworkHandler;
import engine.network.messages.s2c.SoundPlayMessage;
import engine.network.messages.s2c.SoundStopMessage;
import engine.sound.SoundSpec;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import testingUtils.CleanGame;
import testingUtils.MockNetworkHandler;
import testingUtils.NetworkHandlerReset;
import testingUtils.PreRunConfigurationReset;

/** Tests for the {@link SoundTracker} class on a server with two connected clients. */
@CleanGame
public class SoundTrackerTest {

  private static final short CLIENT_A = 1;
  private static final short CLIENT_B = 2;
  private static final int ENTITY_ID = 10;
  private static final int PLAYER_ID_OF_B = 20;
  private static final long SOUND_ID = 100;

  private final NetworkHandlerReset networkHandlerReset = new NetworkHandlerReset();
  private final PreRunConfigurationReset configurationReset = new PreRunConfigurationReset();

  private final SoundTracker tracker = SoundTracker.instance();
  private INetworkHandler network;
  private MockedStatic<NetworkUtils> networkUtils;

  @BeforeEach
  void setup() {
    networkHandlerReset.before();
    configurationReset.before();
    tracker.clear();

    PreRunConfiguration.multiplayerEnabled(true);
    PreRunConfiguration.isNetworkServer(true);
    network = mock(INetworkHandler.class);
    MockNetworkHandler.useNetworkHandler(network);

    networkUtils = mockStatic(NetworkUtils.class);
    networkUtils
        .when(NetworkUtils::getAllConnectedClientIds)
        .thenReturn(Set.of(CLIENT_A, CLIENT_B));
    networkUtils
        .when(() -> NetworkUtils.entityIdsToClientIds(new int[] {PLAYER_ID_OF_B}))
        .thenReturn(Set.of(CLIENT_B));
  }

  @AfterEach
  void cleanup() {
    networkUtils.close();
    tracker.clear();
    configurationReset.after();
    networkHandlerReset.after();
  }

  private static SoundSpec.Builder sound(long instanceId) {
    return SoundSpec.builder("test").instanceId(instanceId);
  }

  // ---- register ----

  @Test
  void registerAndSendReachesAllClientsWithoutTargets() {
    SoundSpec spec = sound(SOUND_ID).build();

    tracker.registerAndSend(spec, ENTITY_ID);

    assertTrue(tracker.isTracked(SOUND_ID));
    verify(network).send(CLIENT_A, new SoundPlayMessage(ENTITY_ID, spec), true);
    verify(network).send(CLIENT_B, new SoundPlayMessage(ENTITY_ID, spec), true);
    verifyNoMoreInteractions(network);
  }

  @Test
  void registerAndSendReachesOnlyTargetedClients() {
    SoundSpec spec = sound(SOUND_ID).targets(PLAYER_ID_OF_B).build();

    tracker.registerAndSend(spec, ENTITY_ID);

    verify(network).send(CLIENT_B, new SoundPlayMessage(ENTITY_ID, spec), true);
    verifyNoMoreInteractions(network);
  }

  @Test
  void registerAndSendIgnoresSoundWithoutClients() {
    networkUtils.when(NetworkUtils::getAllConnectedClientIds).thenReturn(Set.of());

    tracker.registerAndSend(sound(SOUND_ID).build(), ENTITY_ID);

    assertFalse(tracker.isTracked(SOUND_ID));
    verifyNoInteractions(network);
  }

  // ---- canReport ----

  @Test
  void canReportOnlyForClientsThatReceivedTheSound() {
    tracker.registerAndSend(sound(SOUND_ID).targets(PLAYER_ID_OF_B).build(), ENTITY_ID);

    assertTrue(tracker.canReport(CLIENT_B, SOUND_ID));
    assertFalse(tracker.canReport(CLIENT_A, SOUND_ID));
  }

  @Test
  void canReportReturnsFalseForUnknownSound() {
    assertFalse(tracker.canReport(CLIENT_A, SOUND_ID));
  }

  // ---- callbacks ----

  @Test
  void notifySoundFinishedRunsAllCallbacksOnceAndRemovesSound() {
    Runnable first = mock(Runnable.class);
    Runnable second = mock(Runnable.class);
    tracker.registerAndSend(sound(SOUND_ID).build(), ENTITY_ID);
    tracker.registerOnFinished(SOUND_ID, first);
    tracker.registerOnFinished(SOUND_ID, second);

    tracker.notifySoundFinished(SOUND_ID);
    verify(first).run();
    verify(second).run();
    assertFalse(tracker.isTracked(SOUND_ID));
    assertFalse(tracker.canReport(CLIENT_A, SOUND_ID));

    tracker.notifySoundFinished(SOUND_ID);
    verifyNoMoreInteractions(first, second);
  }

  @Test
  void registerOnFinishedIgnoresCallbackForUnknownSound() {
    Runnable callback = mock(Runnable.class);

    tracker.registerOnFinished(SOUND_ID, callback);
    tracker.registerAndSend(sound(SOUND_ID).build(), ENTITY_ID);
    tracker.notifySoundFinished(SOUND_ID);

    verify(callback, never()).run();
  }

  @Test
  void registerOnFinishedIgnoresNullCallback() {
    tracker.registerAndSend(sound(SOUND_ID).build(), ENTITY_ID);

    tracker.registerOnFinished(SOUND_ID, null);

    assertDoesNotThrow(() -> tracker.notifySoundFinished(SOUND_ID));
  }

  // ---- stop ----

  @Test
  void stopSoundInformsOnlyClientsThatReceivedTheSound() {
    Runnable callback = mock(Runnable.class);
    tracker.registerAndSend(sound(SOUND_ID).targets(PLAYER_ID_OF_B).build(), ENTITY_ID);
    tracker.registerOnFinished(SOUND_ID, callback);
    clearInvocations(network);

    tracker.stopSound(SOUND_ID);

    verify(network).send(CLIENT_B, new SoundStopMessage(SOUND_ID), true);
    verifyNoMoreInteractions(network);
    assertFalse(tracker.isTracked(SOUND_ID));
    verify(callback, never()).run();
  }

  @Test
  void stopSoundIgnoresUnknownSound() {
    tracker.stopSound(SOUND_ID);

    verifyNoInteractions(network);
  }

  @Test
  void stopSoundSendsNothingOutsideOfMultiplayer() {
    tracker.registerAndSend(sound(SOUND_ID).build(), ENTITY_ID);
    clearInvocations(network);
    PreRunConfiguration.multiplayerEnabled(false);

    tracker.stopSound(SOUND_ID);

    verifyNoInteractions(network);
    assertFalse(tracker.isTracked(SOUND_ID));
  }

  // ---- resync ----

  @Test
  void resyncSendsOnlyLoopingSoundsToTheGivenClient() {
    SoundSpec looping = sound(SOUND_ID).looping(true).build();
    SoundSpec once = sound(SOUND_ID + 1).looping(false).build();
    tracker.registerAndSend(looping, ENTITY_ID);
    tracker.registerAndSend(once, ENTITY_ID);
    clearInvocations(network);

    tracker.resyncSoundsToClient(CLIENT_A);

    verify(network).send(CLIENT_A, new SoundPlayMessage(ENTITY_ID, looping), true);
    verifyNoMoreInteractions(network);
  }

  @Test
  void resyncSkipsSoundsForOtherClients() {
    tracker.registerAndSend(
        sound(SOUND_ID).looping(true).targets(PLAYER_ID_OF_B).build(), ENTITY_ID);
    clearInvocations(network);

    tracker.resyncSoundsToClient(CLIENT_A);

    verifyNoInteractions(network);
  }

  @Test
  void resyncSkipsFinishedAndStoppedSounds() {
    tracker.registerAndSend(sound(SOUND_ID).looping(true).build(), ENTITY_ID);
    tracker.registerAndSend(sound(SOUND_ID + 1).looping(true).build(), ENTITY_ID);
    tracker.notifySoundFinished(SOUND_ID);
    tracker.stopSound(SOUND_ID + 1);
    clearInvocations(network);

    tracker.resyncSoundsToClient(CLIENT_A);

    verifyNoInteractions(network);
  }

  // ---- clear ----

  @Test
  void clearForgetsAllSounds() {
    tracker.registerAndSend(sound(SOUND_ID).looping(true).build(), ENTITY_ID);
    clearInvocations(network);

    tracker.clear();
    tracker.resyncSoundsToClient(CLIENT_A);

    assertFalse(tracker.isTracked(SOUND_ID));
    verifyNoInteractions(network);
  }
}
