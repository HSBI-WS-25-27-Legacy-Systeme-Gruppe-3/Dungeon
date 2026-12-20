package engine.game;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.controllers.Controllers;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.scenes.scene2d.Stage;
import engine.Entity;
import engine.Game;
import engine.components.DrawComponent;
import engine.components.PlayerComponent;
import engine.components.PositionComponent;
import engine.components.SoundComponent;
import engine.level.DungeonLevel;
import engine.level.Tile;
import engine.level.loader.DungeonLoader;
import engine.level.loader.LevelParser;
import engine.network.ConnectionListener;
import engine.network.MessageDispatcher;
import engine.network.NetworkTelemetry;
import engine.network.SnapshotTranslator;
import engine.network.client.ClientNetwork;
import engine.network.config.DefaultEntitySpawnStrategy;
import engine.network.handler.INetworkHandler;
import engine.network.messages.c2s.InitialWorldReady;
import engine.network.messages.c2s.InputMessage;
import engine.network.messages.s2c.DeltaSnapshotMessage;
import engine.network.messages.s2c.DialogCloseMessage;
import engine.network.messages.s2c.DialogShowMessage;
import engine.network.messages.s2c.EntityDelta;
import engine.network.messages.s2c.EntityDespawnEvent;
import engine.network.messages.s2c.EntitySpawnEvent;
import engine.network.messages.s2c.EntityState;
import engine.network.messages.s2c.GameOverEvent;
import engine.network.messages.s2c.InitialWorldComplete;
import engine.network.messages.s2c.LevelChangeEvent;
import engine.network.messages.s2c.LevelState;
import engine.network.messages.s2c.PrefabChangeMessage;
import engine.network.messages.s2c.SnapshotMessage;
import engine.network.messages.s2c.SoundPlayMessage;
import engine.network.messages.s2c.SoundStopMessage;
import engine.network.server.ClientState;
import engine.network.server.Session;
import engine.network.server.SoundTracker;
import engine.sound.AudioApi;
import engine.sound.SoundSpec;
import engine.sound.player.ISoundPlayer;
import engine.time.PlayClockRuntime;
import engine.tracking.TrackingRuntime;
import engine.utils.Direction;
import engine.utils.EntityIdProvider;
import engine.utils.FontHelper;
import engine.utils.IVoidFunction;
import engine.utils.Point;
import engine.utils.Tuple;
import feature.components.UIComponent;
import feature.entities.CharacterClass;
import feature.entities.HeroBuilder;
import feature.entities.deco.Deco;
import feature.entities.deco.DecoFactory;
import feature.hud.dialogs.DialogContext;
import feature.hud.dialogs.DialogContextKeys;
import feature.hud.dialogs.DialogFactory;
import feature.hud.dialogs.DialogType;
import feature.interaction.InteractionComponent;
import feature.prefabs.PrefabInstance;
import feature.prefabs.PrefabRuntime;
import feature.prefabs.PrefabRuntimeState;
import feature.prefabs.PrefabSide;
import feature.prefabs.PrefabSpawner;
import feature.shader.ShaderSystem;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.security.CodeSource;
import java.security.SecureClassLoader;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

class GameLoopTest {

  @Test
  void handshakeDoesNotStartBeforeInitialWorldIsComplete() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Method method = GameLoop.class.getDeclaredMethod("tryCompleteInitialWorldHandshake");
    method.setAccessible(true);

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(true);

      method.invoke(gameLoop);

      Field readySent = GameLoop.class.getDeclaredField("initialWorldReadySent");
      readySent.setAccessible(true);

      assertFalse(readySent.getBoolean(gameLoop));
    }
  }

  @Test
  void handshakeDoesNotStartWithoutPlayer() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Field worldComplete = GameLoop.class.getDeclaredField("initialWorldCompleteReceived");
    worldComplete.setAccessible(true);
    worldComplete.setBoolean(gameLoop, true);

    Method method = GameLoop.class.getDeclaredMethod("tryCompleteInitialWorldHandshake");
    method.setAccessible(true);

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(true);
      game.when(Game::player).thenReturn(java.util.Optional.empty());

      method.invoke(gameLoop);

      Field readySent = GameLoop.class.getDeclaredField("initialWorldReadySent");
      readySent.setAccessible(true);

      assertFalse(readySent.getBoolean(gameLoop));
    }
  }

  @Test
  void handshakeDoesNotStartOutsideMultiplayerClient() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Field worldComplete = GameLoop.class.getDeclaredField("initialWorldCompleteReceived");
    worldComplete.setAccessible(true);
    worldComplete.setBoolean(gameLoop, true);

    Method method = GameLoop.class.getDeclaredMethod("tryCompleteInitialWorldHandshake");
    method.setAccessible(true);

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(false);

      method.invoke(gameLoop);

      Field readySent = GameLoop.class.getDeclaredField("initialWorldReadySent");
      readySent.setAccessible(true);

      assertFalse(readySent.getBoolean(gameLoop));
    }
  }

  @Test
  void handshakeDoesNotStartTwice() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Field worldComplete = GameLoop.class.getDeclaredField("initialWorldCompleteReceived");
    worldComplete.setAccessible(true);
    worldComplete.setBoolean(gameLoop, true);

    Field readySent = GameLoop.class.getDeclaredField("initialWorldReadySent");
    readySent.setAccessible(true);
    readySent.setBoolean(gameLoop, true);

    Method method = GameLoop.class.getDeclaredMethod("tryCompleteInitialWorldHandshake");
    method.setAccessible(true);

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(true);
      game.when(Game::player).thenReturn(java.util.Optional.of(mock(engine.Entity.class)));

      method.invoke(gameLoop);

      assertTrue(readySent.getBoolean(gameLoop));
      game.verify(Game::network, org.mockito.Mockito.never());
    }
  }

  @Test
  void resetInitialWorldHandshakeClearsAllFlags() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Field worldComplete = GameLoop.class.getDeclaredField("initialWorldCompleteReceived");
    Field readySent = GameLoop.class.getDeclaredField("initialWorldReadySent");
    Field clientReady = GameLoop.class.getDeclaredField("initialWorldClientReady");

    worldComplete.setAccessible(true);
    readySent.setAccessible(true);
    clientReady.setAccessible(true);

    worldComplete.setBoolean(gameLoop, true);
    readySent.setBoolean(gameLoop, true);
    clientReady.setBoolean(gameLoop, true);

    Method method = GameLoop.class.getDeclaredMethod("resetInitialWorldHandshake");
    method.setAccessible(true);
    method.invoke(gameLoop);

    assertFalse(worldComplete.getBoolean(gameLoop));
    assertFalse(readySent.getBoolean(gameLoop));
    assertFalse(clientReady.getBoolean(gameLoop));
  }

  @Test
  void completedHandshakeIsNotRepeated() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Field worldComplete = GameLoop.class.getDeclaredField("initialWorldCompleteReceived");
    worldComplete.setAccessible(true);
    worldComplete.setBoolean(gameLoop, true);

    Field clientReady = GameLoop.class.getDeclaredField("initialWorldClientReady");
    clientReady.setAccessible(true);
    clientReady.setBoolean(gameLoop, true);

    Method method = GameLoop.class.getDeclaredMethod("tryCompleteInitialWorldHandshake");
    method.setAccessible(true);

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(true);

      method.invoke(gameLoop);

      assertTrue(clientReady.getBoolean(gameLoop));
      game.verify(Game::network, org.mockito.Mockito.never());
    }
  }

  @Test
  void failedHandshakeAllowsRetry() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Field worldComplete = GameLoop.class.getDeclaredField("initialWorldCompleteReceived");
    worldComplete.setAccessible(true);
    worldComplete.setBoolean(gameLoop, true);

    Field readySent = GameLoop.class.getDeclaredField("initialWorldReadySent");
    readySent.setAccessible(true);

    Method method = GameLoop.class.getDeclaredMethod("tryCompleteInitialWorldHandshake");
    method.setAccessible(true);

    INetworkHandler network = mock(INetworkHandler.class);

    CompletableFuture<Boolean> retry = new CompletableFuture<>();
    when(network.send(eq((short) 0), any(InitialWorldReady.class), eq(true)))
        .thenReturn(CompletableFuture.completedFuture(false), retry);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<TrackingRuntime> tracking = mockStatic(TrackingRuntime.class)) {
      tracking.when(TrackingRuntime::localTrackingConsent).thenReturn(Optional.empty());
      game.when(Game::isMultiplayerClient).thenReturn(true);
      game.when(Game::player).thenReturn(Optional.of(mock(engine.Entity.class)));
      game.when(Game::network).thenReturn(network);

      method.invoke(gameLoop);

      verify(network).send(eq((short) 0), any(InitialWorldReady.class), eq(true));
      assertFalse(readySent.getBoolean(gameLoop));

      method.invoke(gameLoop);

      verify(network, times(2)).send(eq((short) 0), any(InitialWorldReady.class), eq(true));
      assertTrue(readySent.getBoolean(gameLoop));

      retry.complete(false);
      assertFalse(readySent.getBoolean(gameLoop));
    }
  }

  @Test
  void successfulHandshakeMarksClientReady() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Field worldComplete = GameLoop.class.getDeclaredField("initialWorldCompleteReceived");
    worldComplete.setAccessible(true);
    worldComplete.setBoolean(gameLoop, true);

    Field readySent = GameLoop.class.getDeclaredField("initialWorldReadySent");
    readySent.setAccessible(true);

    Field clientReady = GameLoop.class.getDeclaredField("initialWorldClientReady");
    clientReady.setAccessible(true);

    Method method = GameLoop.class.getDeclaredMethod("tryCompleteInitialWorldHandshake");
    method.setAccessible(true);

    INetworkHandler network = mock(INetworkHandler.class);

    when(network.send(eq((short) 0), any(), eq(true)))
        .thenReturn(CompletableFuture.completedFuture(true));

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<TrackingRuntime> tracking = mockStatic(TrackingRuntime.class)) {
      tracking.when(TrackingRuntime::localTrackingConsent).thenReturn(Optional.empty());
      game.when(Game::isMultiplayerClient).thenReturn(true);
      game.when(Game::player).thenReturn(Optional.of(mock(engine.Entity.class)));
      game.when(Game::network).thenReturn(network);

      method.invoke(gameLoop);

      assertTrue(readySent.getBoolean(gameLoop));
      assertTrue(clientReady.getBoolean(gameLoop));

      org.mockito.Mockito.verify(network).markInitialWorldReady();
    }
  }

  @Test
  void disconnectReasonContainsProvidedReason() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Method method = GameLoop.class.getDeclaredMethod("multiplayerDisconnectReason", String.class);
    method.setAccessible(true);

    String reason = "Connection lost";

    String message = (String) method.invoke(gameLoop, reason);

    assertTrue(message.contains(reason));
  }

  @Test
  void disconnectWithoutReasonReturnsGenericMessage() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Method method = GameLoop.class.getDeclaredMethod("multiplayerDisconnectReason", String.class);
    method.setAccessible(true);

    String message = (String) method.invoke(gameLoop, (String) null);

    assertNotNull(message);
    assertFalse(message.isBlank());
  }

  @Test
  void levelChangeClearsPreviousNetworkState() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    MessageDispatcher dispatcher = new MessageDispatcher();
    INetworkHandler network = mock(INetworkHandler.class);

    when(network.messageDispatcher()).thenReturn(dispatcher);

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(Game::network).thenReturn(network);
      game.when(Game::player).thenReturn(Optional.empty());

      Method setupHandlers = GameLoop.class.getDeclaredMethod("setupMessageHandlers");
      setupHandlers.setAccessible(true);
      setupHandlers.invoke(gameLoop);

      ClientState clientState = mock(ClientState.class);
      Session session = mock(Session.class);

      when(session.clientState()).thenReturn(Optional.of(clientState));

      LevelChangeEvent event = new LevelChangeEvent("test-level", "");

      dispatcher.dispatch(session, event);

      verify(clientState).clearSnapshotBaseline();
      verify(clientState).clearNetworkEntities();
    }
  }

  @Test
  void levelChangeWithoutSessionDoesNotFail() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    MessageDispatcher dispatcher = new MessageDispatcher();
    INetworkHandler network = mock(INetworkHandler.class);
    DungeonLevel level = mock(DungeonLevel.class);

    when(network.messageDispatcher()).thenReturn(dispatcher);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<LevelParser> levelParser = mockStatic(LevelParser.class)) {

      game.when(Game::network).thenReturn(network);
      game.when(Game::player).thenReturn(Optional.empty());

      levelParser.when(() -> LevelParser.parseLevel("", "test-level")).thenReturn(level);

      Method setupHandlers = GameLoop.class.getDeclaredMethod("setupMessageHandlers");
      setupHandlers.setAccessible(true);
      setupHandlers.invoke(gameLoop);

      LevelChangeEvent event = new LevelChangeEvent("test-level", "");

      dispatcher.dispatch(null, event);

      levelParser.verify(() -> LevelParser.parseLevel("", "test-level"));
      game.verify(() -> Game.currentLevel(level));
      game.verify(Game::player);
    }
  }

  @Test
  void setupDisablesFurtherInitialization() throws Exception {
    GameLoop gameLoop = newGameLoop();
    Field doSetupField = GameLoop.class.getDeclaredField("doSetup");
    doSetupField.setAccessible(true);
    doSetupField.setBoolean(gameLoop, true);
    IVoidFunction onSetup = mock(IVoidFunction.class);

    runHeadlessSetup(gameLoop, false, mock(INetworkHandler.class), onSetup);

    verify(onSetup).execute();
    assertFalse(doSetupField.getBoolean(gameLoop));
  }

  @Test
  void setupDoesNotStartNetworkWhenDisabled() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    IVoidFunction onSetup = mock(IVoidFunction.class);

    runHeadlessSetup(newGameLoop(), false, network, onSetup);

    verify(onSetup).execute();
    verify(network, never()).start();
  }

  @Test
  void setupStartsNetworkWhenEnabled() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    IVoidFunction onSetup = mock(IVoidFunction.class);

    runHeadlessSetup(newGameLoop(), true, network, onSetup);

    verify(onSetup).execute();
    verify(network).start();
  }

  private static void runHeadlessSetup(
      GameLoop gameLoop, boolean startNetwork, INetworkHandler network, IVoidFunction onSetup)
      throws ReflectiveOperationException {
    Method setup = GameLoop.class.getDeclaredMethod("setup", boolean.class);
    setup.setAccessible(true);
    Files previousFiles = Gdx.files;
    try (MockedStatic<PreRunConfiguration> configuration = mockStatic(PreRunConfiguration.class);
        MockedStatic<Game> game = mockStatic(Game.class);
        var _ = mockStatic(ECSManagement.class);
        MockedStatic<DungeonLoader> levels = mockStatic(DungeonLoader.class)) {
      configuration.when(PreRunConfiguration::multiplayerEnabled).thenReturn(true);
      configuration.when(PreRunConfiguration::userOnSetup).thenReturn(onSetup);
      game.when(Game::isHeadless).thenReturn(true);
      game.when(Game::network).thenReturn(network);
      levels.when(DungeonLoader::levelOrder).thenReturn(List.of());

      setup.invoke(gameLoop, startNetwork);
    } finally {
      Gdx.files = previousFiles;
    }
  }

  private static Object newIsolatedClientGameLoop() throws ReflectiveOperationException {
    // Mockito initializes classes before intercepting constructors. Keep the static cameras
    // and rendering resources created by client setup outside the shared test class loader.
    String gameLoopClass = GameLoop.class.getName();
    CodeSource codeSource = GameLoop.class.getProtectionDomain().getCodeSource();
    Set<String> isolatedClasses =
        Set.of(gameLoopClass, "engine.systems.CameraSystem", "feature.systems.DebugDrawSystem");
    ClassLoader loader =
        new SecureClassLoader(GameLoop.class.getClassLoader()) {
          @Override
          protected synchronized Class<?> loadClass(String name, boolean resolve)
              throws ClassNotFoundException {
            int nestedClass = name.indexOf('$');
            String owner = nestedClass < 0 ? name : name.substring(0, nestedClass);
            if (!isolatedClasses.contains(owner)) return super.loadClass(name, resolve);
            Class<?> type = findLoadedClass(name);
            if (type == null) {
              try (InputStream bytes =
                  getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                if (bytes == null) throw new ClassNotFoundException(name);
                byte[] data = bytes.readAllBytes();
                // JaCoCo uses the original code location to include these class definitions.
                type = defineClass(name, data, 0, data.length, codeSource);
              } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
              }
            }
            if (resolve) resolveClass(type);
            return type;
          }
        };
    Constructor<?> constructor = loader.loadClass(gameLoopClass).getDeclaredConstructor();
    constructor.setAccessible(true);
    return constructor.newInstance();
  }

  private ConnectionListener createConnectionListener(Object gameLoop) throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    when(network.messageDispatcher()).thenReturn(new MessageDispatcher());
    Method setupClient = gameLoop.getClass().getDeclaredMethod("setupClient");
    setupClient.setAccessible(true);
    Field stage = gameLoop.getClass().getDeclaredField("stage");
    stage.setAccessible(true);
    Object previousStage = stage.get(null);
    Input previousInput = Gdx.input;

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PreRunConfiguration> configuration =
            mockStatic(PreRunConfiguration.class, org.mockito.Mockito.CALLS_REAL_METHODS);
        MockedStatic<ECSManagement> ecs = mockStatic(ECSManagement.class);
        MockedStatic<DungeonLoader> levels = mockStatic(DungeonLoader.class);
        MockedStatic<Controllers> controllers = mockStatic(Controllers.class);
        MockedStatic<WindowEventManager> windows = mockStatic(WindowEventManager.class);
        MockedStatic<FontHelper> fonts = mockStatic(FontHelper.class);
        var batches = mockConstruction(SpriteBatch.class);
        var shapes = mockConstruction(ShapeRenderer.class);
        var stages = mockConstruction(Stage.class)) {
      Gdx.input = mock(Input.class);
      game.when(Game::network).thenReturn(network);
      game.when(Game::windowWidth).thenReturn(1280);
      game.when(Game::windowHeight).thenReturn(720);
      configuration.when(PreRunConfiguration::multiplayerEnabled).thenReturn(true);
      fonts.when(FontHelper::getDefaultFont).thenReturn(mock(BitmapFont.class));

      setupClient.invoke(gameLoop);

      ArgumentCaptor<ConnectionListener> listener =
          ArgumentCaptor.forClass(ConnectionListener.class);
      verify(network).addConnectionListener(listener.capture());
      return listener.getValue();
    } finally {
      Gdx.input = previousInput;
      stage.set(null, previousStage);
    }
  }

  @Test
  void connectionResetsInitialWorldHandshake() throws Exception {
    Object gameLoop = newIsolatedClientGameLoop();

    Field completeReceived = gameLoop.getClass().getDeclaredField("initialWorldCompleteReceived");
    Field readySent = gameLoop.getClass().getDeclaredField("initialWorldReadySent");
    Field clientReady = gameLoop.getClass().getDeclaredField("initialWorldClientReady");

    completeReceived.setAccessible(true);
    readySent.setAccessible(true);
    clientReady.setAccessible(true);

    completeReceived.setBoolean(gameLoop, true);
    readySent.setBoolean(gameLoop, true);
    clientReady.setBoolean(gameLoop, true);

    ConnectionListener listener = createConnectionListener(gameLoop);

    listener.onConnected();

    assertFalse(completeReceived.getBoolean(gameLoop));
    assertFalse(readySent.getBoolean(gameLoop));
    assertFalse(clientReady.getBoolean(gameLoop));
  }

  @Test
  void disconnectBeforeGameplayDoesNotExitGame() throws Exception {
    Object gameLoop = newIsolatedClientGameLoop();

    Field clientReady = gameLoop.getClass().getDeclaredField("initialWorldClientReady");
    clientReady.setAccessible(true);
    clientReady.setBoolean(gameLoop, false);

    ConnectionListener listener = createConnectionListener(gameLoop);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PlayClockRuntime> clock = mockStatic(PlayClockRuntime.class);
        MockedStatic<InputMessage> input = mockStatic(InputMessage.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(true);

      listener.onDisconnected("Connection lost");

      clock.verify(PlayClockRuntime::resetClient);
      input.verify(InputMessage::resetSequence);

      game.verify(() -> Game.exit(any(String.class)), never());
      assertFalse(clientReady.getBoolean(gameLoop));
    }
  }

  @Test
  void disconnectDuringGameplayExitsGame() throws Exception {
    Object gameLoop = newIsolatedClientGameLoop();

    Field clientReady = gameLoop.getClass().getDeclaredField("initialWorldClientReady");
    clientReady.setAccessible(true);
    clientReady.setBoolean(gameLoop, true);

    ConnectionListener listener = createConnectionListener(gameLoop);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PlayClockRuntime> clock = mockStatic(PlayClockRuntime.class);
        MockedStatic<InputMessage> input = mockStatic(InputMessage.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(true);

      listener.onDisconnected("Connection lost");

      clock.verify(PlayClockRuntime::resetClient);
      input.verify(InputMessage::resetSequence);

      game.verify(() -> Game.exit(any(String.class)));

      assertFalse(clientReady.getBoolean(gameLoop));
    }
  }

  @Test
  void disconnectResetsAllHandshakeFlags() throws Exception {
    Object gameLoop = newIsolatedClientGameLoop();

    Field completeReceived = gameLoop.getClass().getDeclaredField("initialWorldCompleteReceived");
    Field readySent = gameLoop.getClass().getDeclaredField("initialWorldReadySent");
    Field clientReady = gameLoop.getClass().getDeclaredField("initialWorldClientReady");

    completeReceived.setAccessible(true);
    readySent.setAccessible(true);
    clientReady.setAccessible(true);

    completeReceived.setBoolean(gameLoop, true);
    readySent.setBoolean(gameLoop, true);
    clientReady.setBoolean(gameLoop, true);

    ConnectionListener listener = createConnectionListener(gameLoop);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PlayClockRuntime> clock = mockStatic(PlayClockRuntime.class);
        MockedStatic<InputMessage> input = mockStatic(InputMessage.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(false);

      listener.onDisconnected("Connection lost");

      clock.verify(PlayClockRuntime::resetClient);
      input.verify(InputMessage::resetSequence);

      assertFalse(completeReceived.getBoolean(gameLoop));
      assertFalse(readySent.getBoolean(gameLoop));
      assertFalse(clientReady.getBoolean(gameLoop));

      game.verify(() -> Game.exit(any(String.class)), never());
    }
  }

  @Test
  void registeredResizableCanBeRemovedOnlyOnce() {
    IResizable resizable = mock(IResizable.class);

    try {
      GameLoop.registerResizable(resizable);

      assertTrue(GameLoop.removeResizable(resizable));
      assertFalse(GameLoop.removeResizable(resizable));
    } finally {
      GameLoop.removeResizable(resizable);
    }
  }

  @Test
  void currentTickReturnsEcsManagementTick() {
    try (MockedStatic<ECSManagement> ecs = mockStatic(ECSManagement.class)) {
      ecs.when(ECSManagement::currentTick).thenReturn(42);

      assertEquals(42, GameLoop.currentTick());

      ecs.verify(ECSManagement::currentTick);
    }
  }

  @Test
  void handshakeExceptionAllowsRetry() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Field worldComplete = GameLoop.class.getDeclaredField("initialWorldCompleteReceived");
    worldComplete.setAccessible(true);
    worldComplete.setBoolean(gameLoop, true);

    Field readySent = GameLoop.class.getDeclaredField("initialWorldReadySent");
    readySent.setAccessible(true);

    Method method = GameLoop.class.getDeclaredMethod("tryCompleteInitialWorldHandshake");
    method.setAccessible(true);

    INetworkHandler network = mock(INetworkHandler.class);

    when(network.send(eq((short) 0), any(InitialWorldReady.class), eq(true)))
        .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Network error")));

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<TrackingRuntime> tracking = mockStatic(TrackingRuntime.class)) {
      tracking.when(TrackingRuntime::localTrackingConsent).thenReturn(Optional.empty());
      game.when(Game::isMultiplayerClient).thenReturn(true);
      game.when(Game::player).thenReturn(Optional.of(mock(engine.Entity.class)));
      game.when(Game::network).thenReturn(network);

      method.invoke(gameLoop);

      assertFalse(readySent.getBoolean(gameLoop));

      method.invoke(gameLoop);

      verify(network, times(2)).send(eq((short) 0), any(InitialWorldReady.class), eq(true));
      verify(network, never()).markInitialWorldReady();
      assertFalse(readySent.getBoolean(gameLoop));
    }
  }

  @Test
  void disconnectWithBlankReasonReturnsGenericMessage() throws Exception {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    GameLoop gameLoop = constructor.newInstance();

    Method method = GameLoop.class.getDeclaredMethod("multiplayerDisconnectReason", String.class);
    method.setAccessible(true);

    String genericMessage = (String) method.invoke(gameLoop, (String) null);
    String blankMessage = (String) method.invoke(gameLoop, "   ");

    assertNotNull(blankMessage);
    assertFalse(blankMessage.isBlank());
    assertEquals(genericMessage, blankMessage);
  }

  @Test
  void prepareForMenuConnectionRejectsNonMultiplayerClient() {
    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(false);

      assertThrows(IllegalStateException.class, GameLoop::prepareForMenuConnection);
    }
  }

  @Test
  void currentWindowWidthFallsBackToConfiguration() throws Exception {
    Method method = GameLoop.class.getDeclaredMethod("currentWindowWidth");
    method.setAccessible(true);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PreRunConfiguration> configuration = mockStatic(PreRunConfiguration.class)) {
      game.when(Game::windowWidth).thenReturn(0);
      configuration.when(PreRunConfiguration::windowWidth).thenReturn(1280);

      assertEquals(1280, method.invoke(null));
    }
  }

  @Test
  void currentWindowHeightFallsBackToConfiguration() throws Exception {
    Method method = GameLoop.class.getDeclaredMethod("currentWindowHeight");
    method.setAccessible(true);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PreRunConfiguration> configuration = mockStatic(PreRunConfiguration.class)) {
      game.when(Game::windowHeight).thenReturn(0);
      configuration.when(PreRunConfiguration::windowHeight).thenReturn(720);

      assertEquals(720, method.invoke(null));
    }
  }

  @Test
  void initialWorldCompleteSendsReadyOnceAndWaitsForAcknowledgment() throws Exception {
    GameLoop gameLoop = newGameLoop();
    INetworkHandler network = mock(INetworkHandler.class);
    MessageDispatcher dispatcher = new MessageDispatcher();
    CompletableFuture<Boolean> acknowledgment = new CompletableFuture<>();
    when(network.messageDispatcher()).thenReturn(dispatcher);
    when(network.send(eq((short) 0), any(InitialWorldReady.class), eq(true)))
        .thenReturn(acknowledgment);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<TrackingRuntime> tracking = mockStatic(TrackingRuntime.class)) {
      game.when(Game::isMultiplayerClient).thenReturn(true);
      game.when(Game::player).thenReturn(Optional.of(mock(Entity.class)));
      game.when(Game::network).thenReturn(network);
      Method setupHandlers = GameLoop.class.getDeclaredMethod("setupMessageHandlers");
      setupHandlers.setAccessible(true);
      setupHandlers.invoke(gameLoop);

      InitialWorldComplete worldComplete = new InitialWorldComplete();
      dispatcher.dispatch(null, worldComplete);
      dispatcher.dispatch(null, worldComplete);

      verify(network).send(eq((short) 0), any(InitialWorldReady.class), eq(true));
      verify(network, never()).markInitialWorldReady();

      acknowledgment.complete(true);
      dispatcher.dispatch(null, worldComplete);

      verify(network).markInitialWorldReady();
      verify(network).send(eq((short) 0), any(InitialWorldReady.class), eq(true));
    }
  }

  @Test
  void clientLevelLoadRemovesLocalEntitiesAndPreservesServerEntities() {
    Entity localEntity = mock(Entity.class);
    Entity serverEntity = mock(Entity.class);
    DungeonLevel newLevel = mock(DungeonLevel.class);
    when(localEntity.isLocal()).thenReturn(true);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PreRunConfiguration> configuration = mockStatic(PreRunConfiguration.class);
        MockedStatic<PrefabSpawner> prefabs = mockStatic(PrefabSpawner.class)) {
      configuration.when(PreRunConfiguration::multiplayerEnabled).thenReturn(true);
      game.when(Game::entities).thenAnswer(invocation -> Stream.of(localEntity, serverEntity));
      game.when(Game::currentLevel).thenReturn(Optional.of(newLevel));

      GameLoop.onLevelLoad.execute();

      game.verify(() -> Game.remove(localEntity));
      game.verify(() -> Game.remove(serverEntity), never());
      prefabs.verify(() -> PrefabSpawner.clear(PrefabSide.CLIENT));
      prefabs.verify(() -> PrefabSpawner.spawn(newLevel, PrefabSide.CLIENT));
    }
  }

  @Test
  @SuppressWarnings("unchecked")
  void resizeNotifiesOnlyRegisteredListenersAndIgnoresInvalidDimensions() throws Exception {
    GameLoop gameLoop = newGameLoop();
    IResizable listener = mock(IResizable.class);
    Field stage = GameLoop.class.getDeclaredField("stage");
    stage.setAccessible(true);
    Object previousStage = stage.get(null);
    Field resizables = GameLoop.class.getDeclaredField("resizables");
    resizables.setAccessible(true);
    Set<IResizable> registered = (Set<IResizable>) resizables.get(null);
    Set<IResizable> previousListeners = new LinkedHashSet<>(registered);

    try {
      stage.set(null, null);
      registered.clear();
      GameLoop.registerResizable(listener);

      gameLoop.resize(0, 720);
      gameLoop.resize(1280, 0);
      gameLoop.resize(1280, 720);
      GameLoop.removeResizable(listener);
      gameLoop.resize(1920, 1080);

      verify(listener).onResize(1280, 720);
      verifyNoMoreInteractions(listener);
    } finally {
      registered.clear();
      registered.addAll(previousListeners);
      stage.set(null, previousStage);
    }
  }

  @Test
  void clientStateReturnsEmptyWithoutSession() throws Exception {
    Method method = GameLoop.class.getDeclaredMethod("clientState", Session.class);
    method.setAccessible(true);

    assertEquals(Optional.empty(), method.invoke(null, (Object) null));
  }

  private static GameLoop newGameLoop() throws ReflectiveOperationException {
    Constructor<GameLoop> constructor = GameLoop.class.getDeclaredConstructor();
    constructor.setAccessible(true);
    return constructor.newInstance();
  }

  @Test
  void duplicateSpawnKeepsOneTrackedInteractableEntity() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    ClientState state = newClientState();
    Session session = sessionWith(state);
    List<Entity> entities = new ArrayList<>();
    Point spawnPoint = new Point(2, 3);
    EntitySpawnEvent spawn =
        EntitySpawnEvent.builder()
            .entityId(42)
            .positionComponent(new PositionComponent(spawnPoint))
            .metadata(Map.of(DefaultEntitySpawnStrategy.METADATA_INTERACTABLE, "true"))
            .build();

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<EntityIdProvider> ids = mockStatic(EntityIdProvider.class)) {
      game.when(Game::levelEntities).thenAnswer(invocation -> entities.stream());
      game.when(() -> Game.add(any(Entity.class)))
          .thenAnswer(
              invocation -> {
                entities.add(invocation.getArgument(0));
                return null;
              });
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(session, spawn);
      dispatcher.dispatch(session, spawn);

      assertEquals(1, entities.size());
      Entity entity = entities.getFirst();
      assertEquals(42, entity.id());
      assertEquals(spawnPoint, entity.fetch(PositionComponent.class).orElseThrow().position());
      assertTrue(entity.fetch(InteractionComponent.class).isPresent());
      assertEquals(Set.of(42), state.networkSyncedEntityIds());
    }
  }

  @Test
  void despawnRemovesMatchingEntityAndUntracksMissingEntity() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    ClientState state = newClientState();
    Session session = sessionWith(state);
    Entity target = mock(Entity.class);
    Entity other = mock(Entity.class);
    when(target.id()).thenReturn(41);
    when(other.id()).thenReturn(42);
    state.trackNetworkEntity(41);
    state.trackNetworkEntity(42);
    state.trackNetworkEntity(43);

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(Game::levelEntities).thenAnswer(invocation -> Stream.of(other, target));
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(session, new EntityDespawnEvent(41, "removed"));
      assertEquals(Set.of(42, 43), state.networkSyncedEntityIds());

      dispatcher.dispatch(session, new EntityDespawnEvent(43, "removed"));
      assertEquals(Set.of(42), state.networkSyncedEntityIds());
      game.verify(() -> Game.remove(target));
      game.verify(() -> Game.remove(any(Entity.class)));
    }
  }

  @Test
  void failedFullSnapshotDoesNotReplaceBaselineOrAcknowledgeTick() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    SnapshotTranslator translator = mock(SnapshotTranslator.class);
    when(network.snapshotTranslator()).thenReturn(translator);
    ClientState state = newClientState();
    LevelState level = new LevelState(Set.of());
    SnapshotMessage baseline = new SnapshotMessage(10, List.of(), level);
    SnapshotMessage incoming = new SnapshotMessage(11, List.of(), level);
    state.rememberAppliedSnapshot(baseline);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<NetworkTelemetry> telemetry = mockStatic(NetworkTelemetry.class)) {
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);
      doThrow(new IllegalStateException("Snapshot application failed"))
          .when(translator)
          .applySnapshot(incoming, dispatcher);

      dispatcher.dispatch(sessionWith(state), incoming);

      verify(translator).applySnapshot(incoming, dispatcher);
      assertEquals(10, state.latestAppliedSnapshotTick());
      assertEquals(Optional.of(baseline), state.latestAppliedSnapshot());
      assertTrue(state.appliedSnapshot(11).isEmpty());
      verify(network, never()).acknowledgeSnapshot(eq(11), anyBoolean());
      verify(network, never()).acknowledgeSnapshot(11);
    }
  }

  @Test
  void deltaWithUnknownBaselineRequestsResyncWithoutApplying() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    SnapshotTranslator translator = mock(SnapshotTranslator.class);
    when(network.snapshotTranslator()).thenReturn(translator);
    ClientState state = newClientState();
    SnapshotMessage baseline = new SnapshotMessage(10, List.of(), new LevelState(Set.of()));
    state.rememberAppliedSnapshot(baseline);
    DeltaSnapshotMessage delta = new DeltaSnapshotMessage(9, 11, List.of(), List.of(), null);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<NetworkTelemetry> telemetry = mockStatic(NetworkTelemetry.class)) {
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(sessionWith(state), delta);

      verify(network).requestSnapshotResync(9, 11);
      verify(translator, never()).applySnapshot(any(), any());
      verify(network, never()).acknowledgeSnapshot(11);
      verify(network, never()).acknowledgeSnapshot(eq(11), anyBoolean());
      assertEquals(Optional.of(baseline), state.latestAppliedSnapshot());
    }
  }

  @Test
  void appliedDeltaRemovesEntitiesAndStoresMaterializedBaseline() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    SnapshotTranslator translator = mock(SnapshotTranslator.class);
    when(network.snapshotTranslator()).thenReturn(translator);
    ClientState state = newClientState();
    Entity removed = mock(Entity.class);
    EntityState previous = EntityState.builder().entityId(41).position(new Point(1, 1)).build();
    EntityState unchanged = EntityState.builder().entityId(42).position(new Point(5, 5)).build();
    EntityState deleted = EntityState.builder().entityId(43).build();
    EntityState changed = EntityState.builder().entityId(41).position(new Point(2, 3)).build();
    LevelState level = new LevelState(Set.of());
    SnapshotMessage baseline =
        new SnapshotMessage(10, List.of(previous, unchanged, deleted), level);
    state.rememberAppliedSnapshot(baseline);
    state.trackNetworkEntity(41);
    state.trackNetworkEntity(42);
    state.trackNetworkEntity(43);
    DeltaSnapshotMessage delta =
        new DeltaSnapshotMessage(
            10, 11, List.of(new EntityDelta(41, changed, Set.of())), List.of(43), null);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<NetworkTelemetry> telemetry = mockStatic(NetworkTelemetry.class)) {
      game.when(() -> Game.findEntityById(43)).thenReturn(Optional.of(removed));
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(sessionWith(state), delta);

      ArgumentCaptor<SnapshotMessage> applied = ArgumentCaptor.forClass(SnapshotMessage.class);
      verify(translator).applySnapshot(applied.capture(), eq(dispatcher));
      assertEquals(11, applied.getValue().serverTick());
      assertEquals(1, applied.getValue().entities().size());
      EntityState appliedEntity = applied.getValue().entities().getFirst();
      assertEquals(41, appliedEntity.entityId());
      assertEquals(changed.position(), appliedEntity.position());
      game.verify(() -> Game.remove(removed));
      assertEquals(Set.of(41, 42), state.networkSyncedEntityIds());
      SnapshotMessage materialized = state.appliedSnapshot(11).orElseThrow();
      assertEquals(
          Map.of(41, new Point(2, 3), 42, new Point(5, 5)),
          materialized.entities().stream()
              .collect(Collectors.toMap(EntityState::entityId, e -> e.position().orElseThrow())));
      assertEquals(level, materialized.levelState());
      verify(network).acknowledgeSnapshot(11);
    }
  }

  @Test
  void fullSnapshotReconcilesEntitiesAndAcknowledgesNewBaseline() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    SnapshotTranslator translator = mock(SnapshotTranslator.class);
    when(network.snapshotTranslator()).thenReturn(translator);
    ClientState state = newClientState();
    Entity removed = mock(Entity.class);
    state.trackNetworkEntity(41);
    state.trackNetworkEntity(42);
    LevelState level = new LevelState(Set.of());
    state.rememberAppliedSnapshot(new SnapshotMessage(10, List.of(), level));
    SnapshotMessage incoming =
        new SnapshotMessage(11, List.of(EntityState.builder().entityId(41).build()), level);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        var _ = mockStatic(NetworkTelemetry.class)) {
      game.when(() -> Game.findEntityById(42)).thenReturn(Optional.of(removed));
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(sessionWith(state), incoming);

      InOrder delivery = inOrder(translator, network);
      delivery.verify(translator).applySnapshot(incoming, dispatcher);
      delivery.verify(network).acknowledgeSnapshot(11, true);
      assertEquals(11, state.latestAppliedSnapshotTick());
      assertEquals(Optional.of(incoming), state.appliedSnapshot(11));
      assertEquals(Set.of(41), state.networkSyncedEntityIds());
      game.verify(() -> Game.remove(removed));
    }
  }

  @Test
  @SuppressWarnings("deprecation")
  void remoteHeroSpawnWithLocalPlayerAppliesServerPositionAndTracksHero() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    ClientState state = newClientState();
    HeroBuilder builder = mock(HeroBuilder.class, RETURNS_SELF);
    Entity localHero = mock(Entity.class);
    Entity remoteHero = mock(Entity.class);
    when(localHero.id()).thenReturn(41);
    PositionComponent remotePosition = new PositionComponent(new Point(1, 1), Direction.DOWN);
    when(remoteHero.fetch(PositionComponent.class)).thenReturn(Optional.of(remotePosition));
    when(builder.build()).thenReturn(remoteHero);
    Point spawnPoint = new Point(4, 7);
    EntitySpawnEvent spawn =
        EntitySpawnEvent.builder()
            .entityId(42)
            .playerComponent(new PlayerComponent(false, "remote"))
            .characterClassId((byte) CharacterClass.WIZARD.ordinal())
            .positionComponent(new PositionComponent(spawnPoint, Direction.LEFT))
            .build();

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PreRunConfiguration> configuration = mockStatic(PreRunConfiguration.class);
        MockedStatic<HeroBuilder> heroes = mockStatic(HeroBuilder.class)) {
      game.when(Game::player).thenReturn(Optional.of(localHero));
      game.when(Game::levelEntities).thenAnswer(_ -> Stream.of(localHero));
      configuration.when(PreRunConfiguration::username).thenReturn("local");
      heroes.when(HeroBuilder::builder).thenReturn(builder);
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(sessionWith(state), spawn);

      verify(builder).id(42);
      verify(builder).characterClass(CharacterClass.WIZARD);
      verify(builder).isLocalPlayer(false);
      verify(builder).username("remote");
      assertEquals(spawnPoint, remotePosition.position());
      assertEquals(Direction.LEFT, remotePosition.viewDirection());
      game.verify(() -> Game.add(remoteHero));
      assertEquals(Set.of(42), state.networkSyncedEntityIds());
    }
  }

  @Test
  void positionalSoundUsesExistingComponentOnSourceEntity() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    Entity source = mock(Entity.class);
    SoundSpec playing = SoundSpec.builder("wind").instanceId(1).build();
    SoundSpec incoming = SoundSpec.builder("steps").instanceId(2).maxDistance(8f).build();
    SoundComponent sounds = new SoundComponent(playing);
    when(source.fetch(SoundComponent.class)).thenReturn(Optional.of(sounds));

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(() -> Game.findEntityById(42)).thenReturn(Optional.of(source));
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(null, new SoundPlayMessage(42, incoming));

      assertEquals(Set.of(playing, incoming), sounds.sounds());
      verify(source, never()).add(any());
      game.verify(Game::audio, never());
    }
  }

  @Test
  void missingSoundSourceFallsBackToHubOnlyForNonPositionalSound() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    AudioApi audio = mock(AudioApi.class);
    Entity hub = mock(Entity.class);
    when(audio.ensureSoundHub()).thenReturn(hub);
    when(hub.fetch(SoundComponent.class)).thenReturn(Optional.empty());
    SoundSpec positional = SoundSpec.builder("steps").instanceId(1).maxDistance(8f).build();
    SoundSpec nonPositional = SoundSpec.builder("music").instanceId(2).build();

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(() -> Game.findEntityById(42)).thenReturn(Optional.empty());
      game.when(Game::audio).thenReturn(audio);
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(null, new SoundPlayMessage(42, positional));
      verify(audio, never()).ensureSoundHub();

      dispatcher.dispatch(null, new SoundPlayMessage(42, nonPositional));

      verify(audio).ensureSoundHub();
      ArgumentCaptor<SoundComponent> component = ArgumentCaptor.forClass(SoundComponent.class);
      verify(hub).add(component.capture());
      assertEquals(Set.of(nonPositional), component.getValue().sounds());
    }
  }

  @Test
  void prefabRemoveUpdatesClientRuntimeAndDespawnsOnlyClientInstance() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    DungeonLevel level = mock(DungeonLevel.class);
    PrefabRuntimeState runtime = new PrefabRuntimeState();
    PrefabInstance removed = new PrefabInstance("gate", "test-prefab", Map.of());
    PrefabInstance retained = new PrefabInstance("bridge", "test-prefab", Map.of());
    List<PrefabInstance> authored = List.of(removed, retained);
    when(level.prefabRuntimeState()).thenReturn(runtime);
    when(level.activePrefabs()).thenAnswer(_ -> runtime.resolve(authored));

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PrefabSpawner> spawner = mockStatic(PrefabSpawner.class)) {
      game.when(Game::currentLevel).thenReturn(Optional.of(level));
      game.when(Game::isMultiplayerClient).thenReturn(true);
      spawner
          .when(() -> PrefabSpawner.batch(any(Runnable.class)))
          .thenAnswer(
              invocation -> {
                invocation.getArgument(0, Runnable.class).run();
                return null;
              });
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(
          null, new PrefabChangeMessage(PrefabChangeMessage.Action.REMOVE, "gate", "", ""));

      assertEquals(List.of(retained), level.activePrefabs());
      spawner.verify(() -> PrefabSpawner.despawnInstance(level, removed, PrefabSide.CLIENT));
      spawner.verify(() -> PrefabSpawner.despawnInstance(eq(level), any(), any()));
      verify(network, never()).broadcast(any(), anyBoolean());
    }
  }

  @Test
  @SuppressWarnings("deprecation")
  void dialogShowOpensDifferentIdEvenWhenSameTypeIsAlreadyOpen() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    DialogType type = () -> "notice";
    DialogContext existing = new DialogContext(type, false, Map.of(), "first-notice");
    DialogContext incoming = new DialogContext(type, false, Map.of(), "second-notice");
    Entity owner = mock(Entity.class);
    UIComponent openDialog = mock(UIComponent.class);
    when(owner.fetch(UIComponent.class)).thenReturn(Optional.of(openDialog));
    when(openDialog.dialogContext()).thenReturn(existing);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<DialogFactory> dialogs = mockStatic(DialogFactory.class)) {
      game.when(Game::levelEntities).thenAnswer(_ -> Stream.of(owner));
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(null, new DialogShowMessage(incoming, true));

      dialogs.verify(() -> DialogFactory.show(incoming, false, true));
    }
  }

  @Test
  @SuppressWarnings("deprecation")
  void dialogCloseForcesOnlyMatchingDialogToClose() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    DialogType type = () -> "notice";
    Entity target = mock(Entity.class);
    Entity other = mock(Entity.class);
    Entity withoutContext = mock(Entity.class);
    UIComponent targetDialog = mock(UIComponent.class);
    UIComponent otherDialog = mock(UIComponent.class);
    UIComponent contextlessDialog = mock(UIComponent.class);
    when(target.fetch(UIComponent.class)).thenReturn(Optional.of(targetDialog));
    when(target.componentStream()).thenAnswer(_ -> Stream.empty());
    when(targetDialog.canBeClosed()).thenReturn(false);
    when(targetDialog.dialogContext())
        .thenReturn(
            new DialogContext(type, false, Map.of(DialogContextKeys.OWNER_ENTITY, 42), "target"));
    when(other.fetch(UIComponent.class)).thenReturn(Optional.of(otherDialog));
    when(otherDialog.dialogContext()).thenReturn(new DialogContext(type, false, Map.of(), "other"));
    when(withoutContext.fetch(UIComponent.class)).thenReturn(Optional.of(contextlessDialog));

    try (MockedStatic<Game> game = mockStatic(Game.class)) {
      game.when(Game::levelEntities).thenAnswer(_ -> Stream.of(withoutContext, other, target));
      game.when(() -> Game.findEntityById(42)).thenReturn(Optional.of(target));
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(null, new DialogCloseMessage("missing"));
      verify(target, never()).remove(UIComponent.class);

      dispatcher.dispatch(null, new DialogCloseMessage("target"));

      verify(target).remove(UIComponent.class);
      verify(other, never()).remove(UIComponent.class);
      verify(withoutContext, never()).remove(UIComponent.class);
      game.verify(() -> Game.remove(target));
      game.verify(() -> Game.remove(any(Entity.class)));
    }
  }

  @Test
  @SuppressWarnings("deprecation")
  void soundStopRemovesOnlyRequestedInstanceAndStopsPlayback() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    ISoundPlayer player = mock(ISoundPlayer.class);
    Entity source = mock(Entity.class);
    long stoppedId = (1L << 32) + 1;
    SoundSpec stopped = SoundSpec.builder("wind").instanceId(stoppedId).build();
    SoundSpec retained = SoundSpec.builder("wind").instanceId(1).build();
    SoundComponent sounds = new SoundComponent(stopped);
    sounds.add(retained);
    when(source.fetch(SoundComponent.class)).thenReturn(Optional.of(sounds));

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PreRunConfiguration> configuration = mockStatic(PreRunConfiguration.class)) {
      configuration.when(PreRunConfiguration::multiplayerEnabled).thenReturn(true);
      configuration.when(PreRunConfiguration::isNetworkServer).thenReturn(false);
      game.when(Game::audio).thenReturn(new AudioApi());
      game.when(Game::soundPlayer).thenReturn(player);
      game.when(Game::levelEntities).thenAnswer(_ -> Stream.of(source));
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(null, new SoundStopMessage(stoppedId));

      assertEquals(Set.of(retained), sounds.sounds());
      verify(player).stopByInstance(stoppedId);
      verifyNoMoreInteractions(player);
    }
  }

  @Test
  void gameOverInvalidatesSavedSessionAndExitsWithServerReason() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    String reason = "all_levels_completed";

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<ClientNetwork> client = mockStatic(ClientNetwork.class)) {
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(null, new GameOverEvent(reason));

      client.verify(ClientNetwork::invalidateLastSessionFile);
      game.verify(() -> Game.exit(reason));
    }
  }

  @Test
  void initialWorldReadyResetsClientPlayClock() throws Exception {
    ConnectionListener listener = createConnectionListener(newIsolatedClientGameLoop());

    try (MockedStatic<PlayClockRuntime> clock = mockStatic(PlayClockRuntime.class)) {
      listener.onInitialWorldReady();

      clock.verify(PlayClockRuntime::resetClient);
    }
  }

  @Test
  void olderFullSnapshotLeavesCurrentWorldAndBaselineUntouched() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    ClientState state = newClientState();
    LevelState level = new LevelState(Set.of());
    SnapshotMessage baseline =
        new SnapshotMessage(10, List.of(EntityState.builder().entityId(41).build()), level);
    SnapshotMessage stale = new SnapshotMessage(9, List.of(), level);
    state.rememberAppliedSnapshot(baseline);
    state.trackNetworkEntity(41);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<NetworkTelemetry> telemetry = mockStatic(NetworkTelemetry.class)) {
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(sessionWith(state), stale);

      telemetry.verify(() -> NetworkTelemetry.recordHandlerStaleSnapshot(false, 9));
      verify(network).messageDispatcher();
      verifyNoMoreInteractions(network);
      assertEquals(Optional.of(baseline), state.latestAppliedSnapshot());
      assertTrue(state.appliedSnapshot(9).isEmpty());
      assertEquals(Set.of(41), state.networkSyncedEntityIds());
      game.verify(() -> Game.remove(any(Entity.class)), never());
    }
  }

  @Test
  void olderDeltaDoesNotRemoveEntitiesOrRequestResync() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    ClientState state = newClientState();
    Entity entity = mock(Entity.class);
    SnapshotMessage baseline =
        new SnapshotMessage(
            10, List.of(EntityState.builder().entityId(41).build()), new LevelState(Set.of()));
    state.rememberAppliedSnapshot(baseline);
    state.trackNetworkEntity(41);
    DeltaSnapshotMessage stale = new DeltaSnapshotMessage(8, 9, List.of(), List.of(41), null);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<NetworkTelemetry> telemetry = mockStatic(NetworkTelemetry.class)) {
      game.when(() -> Game.findEntityById(41)).thenReturn(Optional.of(entity));
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(sessionWith(state), stale);

      telemetry.verify(() -> NetworkTelemetry.recordHandlerStaleSnapshot(true, 9));
      verify(network).messageDispatcher();
      verifyNoMoreInteractions(network);
      assertEquals(Optional.of(baseline), state.latestAppliedSnapshot());
      assertTrue(state.appliedSnapshot(9).isEmpty());
      assertEquals(Set.of(41), state.networkSyncedEntityIds());
      game.verify(() -> Game.remove(entity), never());
    }
  }

  @Test
  void deltaWithoutClientStateDoesNotTouchWorldOrNetwork() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    Session session = mock(Session.class);
    Entity entity = mock(Entity.class);
    when(session.clientState()).thenReturn(Optional.empty());
    DeltaSnapshotMessage delta = new DeltaSnapshotMessage(10, 11, List.of(), List.of(41), null);

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<NetworkTelemetry> telemetry = mockStatic(NetworkTelemetry.class)) {
      game.when(() -> Game.findEntityById(41)).thenReturn(Optional.of(entity));
      MessageDispatcher dispatcher = registerNetworkHandlers(game, network);

      dispatcher.dispatch(session, delta);

      verify(session).clientState();
      verify(network).messageDispatcher();
      verifyNoMoreInteractions(network);
      telemetry.verifyNoInteractions();
      game.verify(() -> Game.remove(entity), never());
    }
  }

  @Test
  void prefabHandlerContainsRuntimeFailureAndAcceptsNextChange() throws Exception {
    INetworkHandler network = mock(INetworkHandler.class);
    MessageDispatcher dispatcher = mock(MessageDispatcher.class);
    when(network.messageDispatcher()).thenReturn(dispatcher);
    PrefabChangeMessage invalid =
        new PrefabChangeMessage(PrefabChangeMessage.Action.PUT, "gate", "bad-type", "");
    PrefabChangeMessage next =
        new PrefabChangeMessage(PrefabChangeMessage.Action.REMOVE, "bridge", "", "");

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PrefabRuntime> prefabs = mockStatic(PrefabRuntime.class)) {
      game.when(Game::network).thenReturn(network);
      prefabs
          .when(() -> PrefabRuntime.apply(invalid))
          .thenThrow(new IllegalArgumentException("Unregistered prefab type"));
      Method setupHandlers = GameLoop.class.getDeclaredMethod("setupMessageHandlers");
      setupHandlers.setAccessible(true);
      setupHandlers.invoke(newGameLoop());
      ArgumentCaptor<BiConsumer<Session, PrefabChangeMessage>> handler = ArgumentCaptor.captor();
      verify(dispatcher).registerHandler(eq(PrefabChangeMessage.class), handler.capture());

      // Invoke the registered handler directly because dispatch also catches handler failures.
      assertDoesNotThrow(() -> handler.getValue().accept(null, invalid));
      handler.getValue().accept(null, next);

      prefabs.verify(() -> PrefabRuntime.apply(invalid));
      prefabs.verify(() -> PrefabRuntime.apply(next));
    }
  }

  @Test
  void serverLevelLoadBroadcastsLevelAndMovesPlayersToStart() {
    INetworkHandler network = mock(INetworkHandler.class);
    SoundTracker sounds = mock(SoundTracker.class);
    ShaderSystem shaders = mock(ShaderSystem.class);
    Entity player = mock(Entity.class);
    Entity previousLevelEntity = mock(Entity.class);
    Entity decoration = mock(Entity.class);
    DrawComponent draw = mock(DrawComponent.class);
    PositionComponent position = new PositionComponent(new Point(8, 9), Direction.LEFT);
    when(player.fetch(PositionComponent.class)).thenReturn(Optional.of(position));
    when(player.fetch(DrawComponent.class)).thenReturn(Optional.of(draw));
    Tile startTile = mock(Tile.class);
    when(startTile.position()).thenReturn(new Point(2, 3));
    DungeonLevel level = mock(DungeonLevel.class);
    Deco deco = mock(Deco.class);
    Point decoPosition = new Point(4, 5);
    when(level.decorations()).thenReturn(List.of(new Tuple<>(deco, decoPosition)));
    List<Boolean> loadNotifications = new ArrayList<>();
    LevelChangeEvent change = new LevelChangeEvent("new-level", "serialized level");

    try (MockedStatic<Game> game = mockStatic(Game.class);
        MockedStatic<PreRunConfiguration> configuration = mockStatic(PreRunConfiguration.class);
        MockedStatic<SoundTracker> soundTracker = mockStatic(SoundTracker.class);
        MockedStatic<ECSManagement> ecs = mockStatic(ECSManagement.class);
        MockedStatic<LevelChangeEvent> levelChanges = mockStatic(LevelChangeEvent.class);
        MockedStatic<PrefabSpawner> prefabs = mockStatic(PrefabSpawner.class);
        MockedStatic<DecoFactory> decorations = mockStatic(DecoFactory.class)) {
      configuration.when(PreRunConfiguration::isNetworkServer).thenReturn(true);
      configuration.when(PreRunConfiguration::multiplayerEnabled).thenReturn(true);
      configuration
          .when(PreRunConfiguration::userOnLevelLoad)
          .thenReturn((Consumer<Boolean>) loadNotifications::add);
      soundTracker.when(SoundTracker::instance).thenReturn(sounds);
      levelChanges.when(LevelChangeEvent::currentLevel).thenReturn(change);
      decorations.when(() -> DecoFactory.createDeco(decoPosition, deco)).thenReturn(decoration);
      ecs.when(ECSManagement::allPlayers).thenAnswer(_ -> Stream.of(player));
      game.when(Game::network).thenReturn(network);
      game.when(Game::currentLevel).thenReturn(Optional.of(level));
      game.when(Game::startTile).thenReturn(Optional.of(startTile));
      game.when(Game::entities).thenAnswer(_ -> Stream.of(player, previousLevelEntity));
      game.when(() -> Game.system(eq(ShaderSystem.class), any()))
          .thenAnswer(
              invocation -> {
                Consumer<ShaderSystem> clear = invocation.getArgument(1);
                clear.accept(shaders);
                return null;
              });

      GameLoop.onLevelLoad.execute();

      verify(network).broadcast(change, true);
      verify(sounds).clear();
      verify(shaders).clear();
      ecs.verify(() -> ECSManagement.remove(player));
      ecs.verify(() -> ECSManagement.add(player));
      game.verify(() -> Game.remove(previousLevelEntity));
      game.verify(() -> Game.remove(player), never());
      assertEquals(new Point(2.5f, 3.5f), position.position());
      assertEquals(Direction.DOWN, position.viewDirection());
      verify(draw).resetState();
      prefabs.verify(() -> PrefabSpawner.clear(PrefabSide.SERVER));
      prefabs.verify(() -> PrefabSpawner.spawn(level, PrefabSide.SERVER));
      prefabs.verify(() -> PrefabSpawner.spawn(level, PrefabSide.CLIENT), never());
      game.verify(() -> Game.add(decoration));
      assertEquals(List.of(true), loadNotifications);
    }
  }

  private static MessageDispatcher registerNetworkHandlers(
      MockedStatic<Game> game, INetworkHandler network) throws ReflectiveOperationException {
    MessageDispatcher dispatcher = new MessageDispatcher();
    when(network.messageDispatcher()).thenReturn(dispatcher);
    game.when(Game::network).thenReturn(network);
    Method setupHandlers = GameLoop.class.getDeclaredMethod("setupMessageHandlers");
    setupHandlers.setAccessible(true);
    setupHandlers.invoke(newGameLoop());
    return dispatcher;
  }

  private static ClientState newClientState() {
    return new ClientState((short) 1, "tester", 1, new byte[] {1}, CharacterClass.WIZARD);
  }

  private static Session sessionWith(ClientState state) {
    Session session = mock(Session.class);
    when(session.clientState()).thenReturn(Optional.of(state));
    return session;
  }
}
