package testingUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.game.PreRunConfiguration;
import engine.game.WindowEventManager;
import engine.network.DefaultSnapshotTranslator;
import engine.network.SnapshotTranslator;
import engine.network.config.DefaultEntitySpawnStrategy;
import engine.network.config.EntitySpawnStrategy;
import engine.network.config.NetworkConfig;
import engine.network.input.InputCommandRouter;
import engine.utils.IVoidFunction;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CallbackResetTest {

  private final CallbackReset reset = new CallbackReset();

  private IVoidFunction frame;
  private IVoidFunction setup;
  private Consumer<Boolean> levelLoad;
  private SnapshotTranslator translator;
  private EntitySpawnStrategy spawn;

  @BeforeEach
  void save() {
    frame = PreRunConfiguration.userOnFrame();
    setup = PreRunConfiguration.userOnSetup();
    levelLoad = PreRunConfiguration.userOnLevelLoad();
    translator = NetworkConfig.SNAPSHOT_TRANSLATOR;
    spawn = NetworkConfig.ENTITY_SPAWN_STRATEGY;
  }

  @AfterEach
  void restore() {
    PreRunConfiguration.userOnFrame(frame);
    PreRunConfiguration.userOnSetup(setup);
    PreRunConfiguration.userOnLevelLoad(levelLoad);
    NetworkConfig.SNAPSHOT_TRANSLATOR = translator;
    NetworkConfig.ENTITY_SPAWN_STRATEGY = spawn;
  }

  @Test
  void clearsAllUserCallbacks() {
    AtomicBoolean frameCalled = new AtomicBoolean(false);
    AtomicBoolean setupCalled = new AtomicBoolean(false);
    AtomicBoolean levelLoadCalled = new AtomicBoolean(false);
    PreRunConfiguration.userOnFrame(() -> frameCalled.set(true));
    PreRunConfiguration.userOnSetup(() -> setupCalled.set(true));
    PreRunConfiguration.userOnLevelLoad(loaded -> levelLoadCalled.set(true));

    reset.before();
    PreRunConfiguration.userOnFrame().execute();
    PreRunConfiguration.userOnSetup().execute();
    PreRunConfiguration.userOnLevelLoad().accept(true);

    assertFalse(frameCalled.get());
    assertFalse(setupCalled.get());
    assertFalse(levelLoadCalled.get());
  }

  @Test
  void resetsNetworkStrategiesToDefault() {
    SnapshotTranslator customTranslator = new DefaultSnapshotTranslator();
    EntitySpawnStrategy customSpawn = new DefaultEntitySpawnStrategy();
    NetworkConfig.SNAPSHOT_TRANSLATOR = customTranslator;
    NetworkConfig.ENTITY_SPAWN_STRATEGY = customSpawn;

    reset.before();

    assertNotSame(customTranslator, NetworkConfig.SNAPSHOT_TRANSLATOR);
    assertInstanceOf(DefaultSnapshotTranslator.class, NetworkConfig.SNAPSHOT_TRANSLATOR);
    assertNotSame(customSpawn, NetworkConfig.ENTITY_SPAWN_STRATEGY);
    assertInstanceOf(DefaultEntitySpawnStrategy.class, NetworkConfig.ENTITY_SPAWN_STRATEGY);
  }

  @Test
  void restoresCallbacksAndStrategiesAfterTheTest() {
    IVoidFunction frameMarker = () -> {};
    IVoidFunction setupMarker = () -> {};
    Consumer<Boolean> levelLoadMarker = loaded -> {};
    SnapshotTranslator translatorMarker = new DefaultSnapshotTranslator();
    EntitySpawnStrategy spawnMarker = new DefaultEntitySpawnStrategy();
    PreRunConfiguration.userOnFrame(frameMarker);
    PreRunConfiguration.userOnSetup(setupMarker);
    PreRunConfiguration.userOnLevelLoad(levelLoadMarker);
    NetworkConfig.SNAPSHOT_TRANSLATOR = translatorMarker;
    NetworkConfig.ENTITY_SPAWN_STRATEGY = spawnMarker;

    reset.before();
    reset.after();

    assertSame(frameMarker, PreRunConfiguration.userOnFrame());
    assertSame(setupMarker, PreRunConfiguration.userOnSetup());
    assertSame(levelLoadMarker, PreRunConfiguration.userOnLevelLoad());
    assertSame(translatorMarker, NetworkConfig.SNAPSHOT_TRANSLATOR);
    assertSame(spawnMarker, NetworkConfig.ENTITY_SPAWN_STRATEGY);
  }

  @Test
  void clearsWindowListenersAndInputHandlers() throws Exception {
    WindowEventManager.registerWindowRefreshListener(() -> {});
    WindowEventManager.registerFocusChangeListener(focus -> {});
    WindowEventManager.registerCloseRequestListener(() -> true);
    InputCommandRouter.register("test:ping", false, context -> {});

    reset.before();

    assertTrue(windowListeners("windowRefreshListeners").isEmpty());
    assertTrue(windowListeners("windowFocusListeners").isEmpty());
    assertTrue(windowListeners("closeRequestedListeners").isEmpty());
    assertTrue(InputCommandRouter.registrations().isEmpty());
  }

  private static List<?> windowListeners(String name) throws Exception {
    Field field = WindowEventManager.class.getDeclaredField(name);
    field.setAccessible(true);
    return (List<?>) field.get(null);
  }
}
