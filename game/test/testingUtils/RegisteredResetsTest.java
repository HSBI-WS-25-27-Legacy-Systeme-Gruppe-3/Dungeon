package testingUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Input;
import engine.systems.input.InputManager;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

/**
 * Prüft, dass die neuen Resets über die Service-Datei bei {@link CleanGame} mitlaufen: sie werden
 * vom {@link ServiceLoader} gefunden und setzen globalen Zustand vor jedem Test zurück, ohne dass
 * ein Test selbst {@code before()} aufruft.
 */
class RegisteredResetsTest {

  private static final String DISABLED_REASON = "only started by RegisteredResetsTest";

  @Test
  void registersTheNewResetsForCleanGame() {
    List<Class<?>> registered = new ArrayList<>();
    ServiceLoader.load(TestStateReset.class).forEach(reset -> registered.add(reset.getClass()));

    assertTrue(registered.contains(InputReset.class), "InputReset");
    assertTrue(registered.contains(IdentifierReset.class), "IdentifierReset");
    assertTrue(registered.contains(TrackingReset.class), "TrackingReset");
    assertTrue(registered.contains(CallbackReset.class), "CallbackReset");
  }

  @Test
  void cleanGameResetsLeftoverInputBeforeEachTest() throws Exception {
    // Zustand hinterlassen, wie ihn ein Test ohne @CleanGame liegen lassen würde.
    pressedKeys().add(Input.Keys.W);
    assertTrue(InputManager.isKeyPressed(Input.Keys.W));

    TestExecutionSummary summary = runScenario(InputScenario.class);

    assertEquals(1, summary.getTestsSucceededCount(), () -> describe(summary));
    assertEquals(0, summary.getTestsFailedCount(), () -> describe(summary));
  }

  @SuppressWarnings("unchecked")
  private static Set<Integer> pressedKeys() throws Exception {
    Field field = InputManager.class.getDeclaredField("pressedKeys");
    field.setAccessible(true);
    return (Set<Integer>) field.get(null);
  }

  private static TestExecutionSummary runScenario(final Class<?> scenario) {
    LauncherDiscoveryRequest request =
        LauncherDiscoveryRequestBuilder.request()
            .selectors(DiscoverySelectors.selectClass(scenario))
            .configurationParameter(
                "junit.jupiter.conditions.deactivate", "org.junit.*DisabledCondition")
            .build();
    SummaryGeneratingListener listener = new SummaryGeneratingListener();
    LauncherFactory.create().execute(request, listener);
    return listener.getSummary();
  }

  private static String describe(final TestExecutionSummary summary) {
    return summary.getFailures().stream()
        .map(f -> f.getTestIdentifier().getDisplayName() + ": " + f.getException())
        .collect(Collectors.joining("\n", "Failures:\n", ""));
  }

  /** Läuft mit @CleanGame und darf keine Taste von einem früheren Test mehr sehen. */
  @CleanGame
  @Disabled(DISABLED_REASON)
  static class InputScenario {

    @Test
    void startsWithoutPressedKeys() {
      assertFalse(InputManager.isKeyPressed(Input.Keys.W));
    }
  }
}
