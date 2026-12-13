package testingUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.Game;
import engine.time.PlayClock;
import engine.tracking.Tracking;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

class TrackingResetTest {

  private static final String OUTBOX_PROPERTY = "dungeon.tracking.outbox";

  private final TrackingReset reset = new TrackingReset();

  @Test
  void blocksSessionStartEvenWhenTheTestConfiguresARoom() throws Exception {
    String property = "dungeon.tracking.disableSessionStart";
    String previousValue = System.getProperty(property);
    reset.before();
    try (MockedStatic<Game> game = Mockito.mockStatic(Game.class)) {
      game.when(Game::isSingleplayer).thenReturn(true);
      Tracking.configureRoom("tracking-reset-test", Optional.empty(), true);

      Method start = Tracking.class.getDeclaredMethod("startSingleplayerSession", int.class);
      start.setAccessible(true);
      start.invoke(null, 0);

      assertTrue((boolean) get("sessionStartAttempted"));
      assertNull(get("session"));
    } finally {
      reset.after();
      set("explicitConfig", null);
      set("sessionStartAttempted", false);
    }
    assertEquals(previousValue, System.getProperty(property));
  }

  @Test
  void clearsSessionOutcomeAndRoom() throws Exception {
    set("session", mockSession());
    set("clientRoomId", "room-1");
    set("sessionStartAttempted", true);
    set("trackingAllowed", false);
    set("outcome", Optional.of(PlayClock.Outcome.SUCCESS));

    reset.before();
    try {
      assertNull(get("session"));
      assertNull(get("clientRoomId"));
      assertFalse((boolean) get("sessionStartAttempted"));
      assertTrue((boolean) get("trackingAllowed"));
      assertEquals(Optional.empty(), get("outcome"));
    } finally {
      reset.after();
    }
  }

  @Test
  void redirectsOutboxToATemporaryDirectory() {
    String previous = System.getProperty(OUTBOX_PROPERTY);
    try {
      System.clearProperty(OUTBOX_PROPERTY);

      reset.before();

      try {
        String outbox = System.getProperty(OUTBOX_PROPERTY);
        assertTrue(outbox != null, "Ablageordner muss gesetzt sein");
        Path tmp = Path.of(System.getProperty("java.io.tmpdir"));
        assertTrue(
            Path.of(outbox).startsWith(tmp),
            "Ablageordner muss im temporären Verzeichnis liegen, war: " + outbox);
      } finally {
        reset.after();
      }
      assertNull(System.getProperty(OUTBOX_PROPERTY));
    } finally {
      if (previous == null) {
        System.clearProperty(OUTBOX_PROPERTY);
      } else {
        System.setProperty(OUTBOX_PROPERTY, previous);
      }
    }
  }

  private static Object mockSession() throws Exception {
    return Mockito.mock(Class.forName("engine.tracking.TrackingSession"));
  }

  private static void set(String name, Object value) throws Exception {
    Field field = Tracking.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(null, value);
  }

  private static Object get(String name) throws Exception {
    Field field = Tracking.class.getDeclaredField(name);
    field.setAccessible(true);
    return field.get(null);
  }
}
