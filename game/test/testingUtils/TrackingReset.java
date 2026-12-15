package testingUtils;

import engine.tracking.Tracking;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;

/**
 * Setzt vor jedem Test das Tracking auf den Ausgangszustand: keine laufende Session, kein Ergebnis
 * und keine Raum-Kennung. Zusätzlich wird der Ablageordner für Tracking-Dateien auf ein temporäres
 * Verzeichnis umgelenkt, damit kein versehentlicher Sessionstart echte Dateien anlegt. Während des
 * Tests bleibt der Start einer Tracking-Session gesperrt.
 */
public final class TrackingReset implements TestStateReset {

  // System-Property, über die TrackingConfig den Ablageordner liest (engine.tracking).
  private static final String OUTBOX_PROPERTY = "dungeon.tracking.outbox";
  private static final String DISABLE_SESSION_START_PROPERTY =
      "dungeon.tracking.disableSessionStart";
  private static final String TEST_OUTBOX =
      Path.of(System.getProperty("java.io.tmpdir"), "dungeon-tracking-test-outbox").toString();

  private String previousOutbox;
  private String previousDisableSessionStart;

  /** Setzt die statischen Felder von {@link Tracking} zurück und lenkt den Ablageordner um. */
  @Override
  public void before() {
    previousOutbox = System.setProperty(OUTBOX_PROPERTY, TEST_OUTBOX);
    try {
      set("explicitConfig", null);
      set("session", null);
      set("sessionStartAttempted", false);
      set("trackingAllowed", true);
      set("outcome", Optional.empty());
      set("clientRoomId", null);
      set("persistenceFailure", null);
      set("warningShownFor", null);
      pendingPuzzleStarts().clear();
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("Tracking konnte nicht zurückgesetzt werden", e);
    }
    previousDisableSessionStart = System.setProperty(DISABLE_SESSION_START_PROPERTY, "true");
  }

  /** Stellt den vorherigen Ablageordner und die Einstellung für den Sessionstart wieder her. */
  @Override
  public void after() {
    restoreProperty(OUTBOX_PROPERTY, previousOutbox);
    restoreProperty(DISABLE_SESSION_START_PROPERTY, previousDisableSessionStart);
  }

  private static void restoreProperty(String name, String previousValue) {
    if (previousValue == null) {
      System.clearProperty(name);
    } else {
      System.setProperty(name, previousValue);
    }
  }

  private static void set(String name, Object value) throws ReflectiveOperationException {
    Field field = Tracking.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(null, value);
  }

  private static Set<?> pendingPuzzleStarts() throws ReflectiveOperationException {
    Field field = Tracking.class.getDeclaredField("PENDING_PUZZLE_STARTS");
    field.setAccessible(true);
    return (Set<?>) field.get(null);
  }
}
