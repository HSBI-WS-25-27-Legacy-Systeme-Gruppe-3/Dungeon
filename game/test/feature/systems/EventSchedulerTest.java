package feature.systems;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

import com.badlogic.gdx.utils.TimeUtils;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testingUtils.CleanGame;

@CleanGame
class EventSchedulerTest {

  @BeforeEach
  void setUp() {
    EventScheduler.clear();
  }

  @AfterEach
  void tearDown() {
    EventScheduler.clear();
  }

  @Test
  void selfCancellationDoesNotRemoveNextAction() {
    EventScheduler scheduler = new EventScheduler();

    AtomicReference<EventScheduler.ScheduledAction> first = new AtomicReference<>();

    AtomicInteger executions = new AtomicInteger();

    try (var clock = mockStatic(TimeUtils.class)) {
      clock.when(TimeUtils::millis).thenReturn(1000L);

      first.set(EventScheduler.scheduleAction(() -> EventScheduler.cancelAction(first.get()), 0));

      var second = EventScheduler.scheduleAction(() -> executions.incrementAndGet(), 100);

      scheduler.execute();

      assertFalse(EventScheduler.isScheduled(first.get()));
      assertTrue(EventScheduler.isScheduled(second));
      assertEquals(0, executions.get());

      clock.when(TimeUtils::millis).thenReturn(1100L);

      scheduler.execute();
      scheduler.execute();

      assertEquals(1, executions.get());
      assertFalse(EventScheduler.isScheduled(second));
    }
  }
}
