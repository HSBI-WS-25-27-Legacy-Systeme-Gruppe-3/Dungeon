package testingUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.time.PlayClock;
import engine.tracking.Tracking;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class TrackingResetTest {

  private static final String OUTBOX_PROPERTY = "dungeon.tracking.outbox";

  private final TrackingReset reset = new TrackingReset();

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

      String outbox = System.getProperty(OUTBOX_PROPERTY);
      assertTrue(outbox != null, "Ablageordner muss gesetzt sein");
      Path tmp = Path.of(System.getProperty("java.io.tmpdir"));
      assertTrue(
          Path.of(outbox).startsWith(tmp),
          "Ablageordner muss im temporären Verzeichnis liegen, war: " + outbox);

      reset.after();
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
