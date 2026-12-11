package feature.inventory.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Holds at most three recent pickup notices, each with its own two-second lifetime. */
final class ItemPickupPopupQueue {

  static final int MAX_VISIBLE = 3;

  record Entry(long id, ItemPickupPopup.Notice notice, long receivedAt) {}

  private final Deque<Entry> entries = new ArrayDeque<>();
  private long nextId;

  void enqueue(ItemPickupPopup.Notice notice, long now) {
    expire(now);
    if (entries.size() == MAX_VISIBLE) entries.removeFirst();
    entries.addLast(new Entry(++nextId, notice, now));
  }

  List<Entry> active(long now) {
    expire(now);
    return List.copyOf(entries);
  }

  void clear() {
    entries.clear();
  }

  private void expire(long now) {
    entries.removeIf(entry -> now - entry.receivedAt() >= ItemPickupPopup.DISPLAY_DURATION_MS);
  }
}
