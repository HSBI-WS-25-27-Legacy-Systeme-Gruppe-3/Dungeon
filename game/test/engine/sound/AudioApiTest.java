package engine.sound;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyShort;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import engine.Entity;
import engine.Game;
import engine.components.PositionComponent;
import engine.components.SoundComponent;
import engine.game.PreRunConfiguration;
import engine.network.NetworkUtils;
import engine.network.handler.INetworkHandler;
import engine.network.messages.s2c.SoundPlayMessage;
import engine.network.messages.s2c.SoundStopMessage;
import engine.network.server.SoundTracker;
import engine.utils.Point;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import testingUtils.CleanGame;
import testingUtils.MockNetworkHandler;
import testingUtils.NetworkHandlerReset;
import testingUtils.PreRunConfigurationReset;

/**
 * Tests for the {@link AudioApi} class.
 *
 * <p>The tests start in single player. {@link #startAsServer()} and {@link #startAsClient()} switch
 * to multiplayer.
 */
@CleanGame
public class AudioApiTest {

  private static final short CLIENT_ID = 1;

  private final NetworkHandlerReset networkHandlerReset = new NetworkHandlerReset();
  private final PreRunConfigurationReset configurationReset = new PreRunConfigurationReset();

  private AudioApi audio;
  private INetworkHandler network;
  private MockedStatic<NetworkUtils> networkUtils;

  @BeforeEach
  void setup() {
    networkHandlerReset.before();
    configurationReset.before();
    SoundTracker.instance().clear();

    network = mock(INetworkHandler.class);
    MockNetworkHandler.useNetworkHandler(network);
    audio = new AudioApi();
    forgetSoundHub();
  }

  @AfterEach
  void cleanup() {
    if (networkUtils != null) networkUtils.close();
    SoundTracker.instance().clear();
    configurationReset.after();
    networkHandlerReset.after();
  }

  /** Switches to a server with one connected client. */
  private void startAsServer() {
    PreRunConfiguration.multiplayerEnabled(true);
    PreRunConfiguration.isNetworkServer(true);
    networkUtils = mockStatic(NetworkUtils.class);
    networkUtils.when(NetworkUtils::getAllConnectedClientIds).thenReturn(Set.of(CLIENT_ID));
  }

  private void startAsClient() {
    PreRunConfiguration.multiplayerEnabled(true);
    PreRunConfiguration.isNetworkServer(false);
  }

  /**
   * The id of the SoundHub is static. {@link CleanGame} restarts the entity ids for every test, so
   * the id from an earlier test could belong to another entity. Creating and removing a hub
   * replaces it with an id that is not used again in this test.
   */
  private void forgetSoundHub() {
    Game.remove(audio.ensureSoundHub());
  }

  private static Entity entityInGame() {
    Entity entity = new Entity("speaker");
    Game.add(entity);
    return entity;
  }

  private static Set<SoundSpec> soundsOf(Entity entity) {
    return entity.fetch(SoundComponent.class).orElseThrow().sounds();
  }

  private static List<Entity> entitiesNamed(String name) {
    return Game.levelEntities().filter(entity -> entity.name().startsWith(name)).toList();
  }

  private SoundPlayMessage sentPlayMessage() {
    ArgumentCaptor<SoundPlayMessage> message = ArgumentCaptor.forClass(SoundPlayMessage.class);
    verify(network).send(eq(CLIENT_ID), message.capture(), eq(true));
    return message.getValue();
  }

  // ---- instance ids ----

  @Test
  void instanceIdsAreUniqueAndPositive() {
    long first = audio.newInstanceId();
    long second = audio.newInstanceId();

    assertTrue(first > 0);
    assertTrue(second > 0);
    assertNotEquals(first, second);
  }

  @Test
  void localInstanceIdsAreNegative() {
    assertTrue(audio.newLocalInstanceId() < 0);
  }

  // ---- play in single player ----

  @Test
  void playOnEntityRejectsNullEntity() {
    SoundSpec.Builder sound = SoundSpec.builder("test");

    assertThrows(IllegalArgumentException.class, () -> audio.playOnEntity(null, sound));
  }

  @Test
  void playOnEntityCreatesSoundComponent() {
    Entity entity = entityInGame();

    long id = audio.playOnEntity(entity, SoundSpec.builder("test").volume(0.3f).looping(true));

    Set<SoundSpec> sounds = soundsOf(entity);
    assertEquals(1, sounds.size());
    SoundSpec spec = sounds.iterator().next();
    assertEquals(id, spec.instanceId());
    assertEquals("test", spec.soundName());
    assertEquals(0.3f, spec.baseVolume());
    assertTrue(spec.looping());
    verify(network, never()).send(anyShort(), any(), anyBoolean());
  }

  @Test
  void playOnEntityReusesExistingSoundComponent() {
    Entity entity = entityInGame();
    SoundComponent component = new SoundComponent();
    entity.add(component);

    audio.playOnEntity(entity, SoundSpec.builder("first"));
    audio.playOnEntity(entity, SoundSpec.builder("second"));

    assertSame(component, entity.fetch(SoundComponent.class).orElseThrow());
    assertEquals(2, component.sounds().size());
  }

  @Test
  void playOnEntityKeepsGivenInstanceId() {
    Entity entity = entityInGame();

    long id = audio.playOnEntity(entity, SoundSpec.builder("test").instanceId(42));

    assertEquals(42, id);
    assertEquals(42, soundsOf(entity).iterator().next().instanceId());
  }

  @Test
  void playGlobalPlaysOnSoundHubWithInfiniteDistance() {
    long id = audio.playGlobal(SoundSpec.builder("test").maxDistance(5));

    List<Entity> hubs = entitiesNamed("SoundHub");
    assertEquals(1, hubs.size());
    SoundSpec spec = soundsOf(hubs.getFirst()).iterator().next();
    assertEquals(id, spec.instanceId());
    assertEquals(-1f, spec.maxDistance());
  }

  @Test
  void playGlobalReusesSoundHub() {
    audio.playGlobal(SoundSpec.builder("first"));
    audio.playGlobal(SoundSpec.builder("second"));

    List<Entity> hubs = entitiesNamed("SoundHub");
    assertEquals(1, hubs.size());
    assertEquals(2, soundsOf(hubs.getFirst()).size());
  }

  @Test
  void playGlobalDoesNotUseForeignEntityWithReusedSoundHubId() {
    Entity oldHub = audio.ensureSoundHub();
    int id = oldHub.id();
    Game.remove(oldHub);

    Entity foreignEntity = new Entity(id, "speaker");
    Game.add(foreignEntity);
    assertSame(foreignEntity, Game.findEntityById(id).orElseThrow());
    assertTrue(foreignEntity.fetch(SoundComponent.class).isEmpty());

    long soundId = audio.playGlobal(SoundSpec.builder("test"));

    assertAll(
        () -> assertTrue(foreignEntity.fetch(SoundComponent.class).isEmpty()),
        () -> {
          List<Entity> hubs = entitiesNamed("SoundHub");
          assertEquals(1, hubs.size());
          Entity newHub = hubs.getFirst();
          assertNotSame(oldHub, newHub);
          Set<SoundSpec> sounds = soundsOf(newHub);
          assertEquals(1, sounds.size());
          SoundSpec sound = sounds.iterator().next();
          assertEquals(soundId, sound.instanceId());
          assertEquals("test", sound.soundName());
        });
  }

  @Test
  void ensureSoundHubCreatesNewHubIfOldOneWasRemoved() {
    Entity oldHub = audio.ensureSoundHub();
    assertSame(oldHub, audio.ensureSoundHub());

    Game.remove(oldHub);
    Entity newHub = audio.ensureSoundHub();

    assertNotSame(oldHub, newHub);
    assertEquals(List.of(newHub), entitiesNamed("SoundHub"));
  }

  @Test
  void audioApiInstancesReuseTheirOwnSoundHubs() {
    AudioApi otherAudio = new AudioApi();
    Entity firstHub = audio.ensureSoundHub();
    Entity secondHub = otherAudio.ensureSoundHub();

    assertNotSame(firstHub, secondHub);
    assertSame(firstHub, audio.ensureSoundHub());
    assertSame(secondHub, otherAudio.ensureSoundHub());
    assertSame(firstHub, Game.findEntityById(firstHub.id()).orElseThrow());
    assertSame(secondHub, Game.findEntityById(secondHub.id()).orElseThrow());
  }

  @Test
  void playAtPositionUsesTemporaryEntityUntilSoundIsFinished() {
    Point position = new Point(3, 4);

    long id = audio.playAtPosition(position, SoundSpec.builder("test"));

    List<Entity> entities = entitiesNamed("TempSoundEntity");
    assertEquals(1, entities.size());
    Entity entity = entities.getFirst();
    assertEquals(position, entity.fetch(PositionComponent.class).orElseThrow().position());
    assertEquals(id, soundsOf(entity).iterator().next().instanceId());

    audio.notifySoundFinished(id);

    assertTrue(entitiesNamed("TempSoundEntity").isEmpty());
  }

  // ---- stop in single player ----

  @Test
  void stopInstanceRemovesOnlyThisSoundAndItsCallback() {
    Entity entity = entityInGame();
    long stopped = audio.playOnEntity(entity, SoundSpec.builder("stopped"));
    long playing = audio.playOnEntity(entity, SoundSpec.builder("playing"));
    Runnable stoppedCallback = mock(Runnable.class);
    Runnable playingCallback = mock(Runnable.class);
    audio.registerOnFinished(stopped, stoppedCallback);
    audio.registerOnFinished(playing, playingCallback);

    assertTrue(audio.stopInstance(stopped));

    assertEquals(List.of(playing), soundsOf(entity).stream().map(SoundSpec::instanceId).toList());
    audio.notifySoundFinished(stopped);
    audio.notifySoundFinished(playing);
    verify(stoppedCallback, never()).run();
    verify(playingCallback).run();
  }

  @Test
  void stopInstanceStopsSoundThatIsOnlyKnownToThePlayer() {
    long id = audio.newLocalInstanceId();
    Game.soundPlayer().playWithInstance(id, "test", 0.5f, false, 1f, 0f, null);

    assertTrue(audio.stopInstance(id));
    assertTrue(Game.soundPlayer().get(id).isEmpty());
  }

  @Test
  void stopInstanceReturnsFalseForUnknownSound() {
    entityInGame().add(new SoundComponent());

    assertFalse(audio.stopInstance(999));
  }

  @Test
  void stopAllOnEntityRemovesSoundsAndCallbacksOfThisEntity() {
    Entity entity = entityInGame();
    Entity other = entityInGame();
    long first = audio.playOnEntity(entity, SoundSpec.builder("first"));
    long second = audio.playOnEntity(entity, SoundSpec.builder("second"));
    audio.playOnEntity(other, SoundSpec.builder("other"));
    Runnable callback = mock(Runnable.class);
    audio.registerOnFinished(first, callback);
    audio.registerOnFinished(second, callback);

    audio.stopAllOnEntity(entity);

    assertTrue(soundsOf(entity).isEmpty());
    assertEquals(1, soundsOf(other).size());
    audio.notifySoundFinished(first);
    audio.notifySoundFinished(second);
    verify(callback, never()).run();
  }

  @Test
  void stopAllOnEntityIgnoresNullAndEntitiesWithoutSounds() {
    Entity silent = entityInGame();

    assertDoesNotThrow(() -> audio.stopAllOnEntity(null));
    assertDoesNotThrow(() -> audio.stopAllOnEntity(silent));
    assertTrue(silent.fetch(SoundComponent.class).isEmpty());
  }

  // ---- callbacks in single player ----

  @Test
  void notifySoundFinishedRunsAllCallbacksOnce() {
    Runnable first = mock(Runnable.class);
    Runnable second = mock(Runnable.class);
    audio.registerOnFinished(7, first);
    audio.registerOnFinished(7, second);

    audio.notifySoundFinished(7);
    verify(first).run();
    verify(second).run();

    audio.notifySoundFinished(7);
    verifyNoMoreInteractions(first, second);
  }

  @Test
  void notifySoundFinishedDoesNotRunCallbacksOfOtherSounds() {
    Runnable callback = mock(Runnable.class);
    audio.registerOnFinished(7, callback);

    audio.notifySoundFinished(8);

    verify(callback, never()).run();
  }

  @Test
  void registerOnFinishedIgnoresNullCallback() {
    audio.registerOnFinished(7, null);

    assertDoesNotThrow(() -> audio.notifySoundFinished(7));
  }

  @Test
  void unregisterOnFinishedRemovesAllCallbacks() {
    Runnable callback = mock(Runnable.class);
    audio.registerOnFinished(7, callback);
    audio.registerOnFinished(7, callback);

    audio.unregisterOnFinished(7);
    audio.notifySoundFinished(7);

    verify(callback, never()).run();
  }

  @Test
  void unregisterOnFinishedIgnoresUnknownSound() {
    assertDoesNotThrow(() -> audio.unregisterOnFinished(999));
  }

  // ---- server ----

  @Test
  void serverSendsSoundToClientsInsteadOfPlayingIt() {
    startAsServer();
    Entity entity = entityInGame();

    long id = audio.playOnEntity(entity, SoundSpec.builder("test"));

    SoundPlayMessage message = sentPlayMessage();
    assertEquals(entity.id(), message.entityId());
    assertEquals(id, message.soundSpec().instanceId());
    assertEquals("test", message.soundSpec().soundName());
    assertTrue(entity.fetch(SoundComponent.class).isEmpty());
  }

  @Test
  void serverSendsGlobalSoundForSharedSoundHub() {
    startAsServer();

    audio.playGlobal(SoundSpec.builder("test").maxDistance(5));

    Entity hub = audio.ensureSoundHub();
    assertFalse(hub.isLocal());
    SoundPlayMessage message = sentPlayMessage();
    assertEquals(hub.id(), message.entityId());
    assertEquals(-1f, message.soundSpec().maxDistance());
  }

  @Test
  void serverRemovesTemporaryEntityWhenSoundIsFinished() {
    startAsServer();

    long id = audio.playAtPosition(new Point(3, 4), SoundSpec.builder("test"));
    assertEquals(1, entitiesNamed("TempSoundEntity").size());

    audio.notifySoundFinished(id);

    assertTrue(entitiesNamed("TempSoundEntity").isEmpty());
  }

  @Test
  void serverRunsCallbacksOnceWhenSoundIsFinished() {
    startAsServer();
    Runnable callback = mock(Runnable.class);
    long id = audio.playOnEntity(entityInGame(), SoundSpec.builder("test"));
    audio.registerOnFinished(id, callback);

    audio.notifySoundFinished(id);
    verify(callback).run();

    audio.notifySoundFinished(id);
    verifyNoMoreInteractions(callback);
  }

  @Test
  void serverStopsSoundOnClientsAndDropsCallback() {
    startAsServer();
    Runnable callback = mock(Runnable.class);
    long id = audio.playOnEntity(entityInGame(), SoundSpec.builder("test"));
    audio.registerOnFinished(id, callback);

    assertTrue(audio.stopInstance(id));

    verify(network).send(CLIENT_ID, new SoundStopMessage(id), true);
    audio.notifySoundFinished(id);
    verify(callback, never()).run();
  }

  /**
   * Documents the current behavior: on the server the callbacks are stored in the {@link
   * SoundTracker}, but {@link AudioApi#unregisterOnFinished(long)} only clears the callbacks of the
   * {@link AudioApi}.
   */
  @Test
  void serverKeepsCallbackAfterUnregister() {
    startAsServer();
    Runnable callback = mock(Runnable.class);
    long id = audio.playOnEntity(entityInGame(), SoundSpec.builder("test"));
    audio.registerOnFinished(id, callback);

    audio.unregisterOnFinished(id);
    audio.notifySoundFinished(id);

    verify(callback).run();
  }

  /**
   * Documents the current behavior: on the server the entity has no {@link SoundComponent}, so
   * {@link AudioApi#stopAllOnEntity(Entity)} finds no sounds and the clients keep playing.
   */
  @Test
  void serverDoesNotStopSoundsWithStopAllOnEntity() {
    startAsServer();
    Entity entity = entityInGame();
    long id = audio.playOnEntity(entity, SoundSpec.builder("test"));

    audio.stopAllOnEntity(entity);

    assertTrue(SoundTracker.instance().canReport(CLIENT_ID, id));
    verify(network, never()).send(anyShort(), any(SoundStopMessage.class), anyBoolean());
  }

  // ---- client ----

  @Test
  void clientPlaysSoundLocallyWithoutSendingIt() {
    startAsClient();
    Entity entity = entityInGame();

    long id = audio.playOnEntity(entity, SoundSpec.builder("test"));

    assertEquals(id, soundsOf(entity).iterator().next().instanceId());
    verify(network, never()).send(anyShort(), any(), anyBoolean());
  }

  @Test
  void clientCreatesLocalSoundHub() {
    startAsClient();

    audio.playGlobal(SoundSpec.builder("test"));

    Entity hub = audio.ensureSoundHub();
    assertTrue(hub.isLocal());
    assertEquals(1, soundsOf(hub).size());
  }
}
