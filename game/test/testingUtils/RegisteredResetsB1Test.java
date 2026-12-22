package testingUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Game;
import engine.game.ECSManagement;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

class RegisteredResetsB1Test {

  private static final String DISABLED_REASON = "only started by RegisteredResetsB1Test";

  @Test
  void registersTheB1ResetsForCleanGame() {
    List<Class<?>> registered = new ArrayList<>();
    ServiceLoader.load(TestStateReset.class).forEach(reset -> registered.add(reset.getClass()));

    assertTrue(registered.contains(NetworkHandlerReset.class), "NetworkHandlerReset");
    assertTrue(registered.contains(PlayClockReset.class), "PlayClockReset");
    assertTrue(registered.contains(PreRunConfigurationReset.class), "PreRunConfigurationReset");
  }

  @Test
  void cleanGameResetsLeftoverTickBeforeEachTest() throws Exception {
    setTick(5);
    assertEquals(5, Game.currentTick());

    TestExecutionSummary summary = runScenario(TickScenario.class);

    assertEquals(1, summary.getTestsSucceededCount(), () -> describe(summary));
    assertEquals(0, summary.getTestsFailedCount(), () -> describe(summary));
  }

  private static void setTick(final int value) throws Exception {
    Field field = ECSManagement.class.getDeclaredField("currentTick");
    field.setAccessible(true);
    field.setInt(null, value);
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

  @CleanGame
  @Disabled(DISABLED_REASON)
  static class TickScenario {

    @Test
    void startsAtTickZero() {
      assertEquals(0, Game.currentTick());
    }
  }
}
