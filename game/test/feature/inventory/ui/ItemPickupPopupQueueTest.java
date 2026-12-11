package feature.inventory.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Checks notification lifetimes and burst handling without a clock or graphics backend. */
class ItemPickupPopupQueueTest {

  private static final ItemPickupPopup.Notice NOTICE =
      new ItemPickupPopup.Notice("Arrow", "arrow.png", 0, 0, 0, 0, 5, false);

  @Test
  void displaysThreeRecentNoticesAndEvictsTheOldestOnTheFourth() {
    ItemPickupPopupQueue queue = new ItemPickupPopupQueue();
    queue.enqueue(NOTICE, 100);
    queue.enqueue(NOTICE, 200);
    queue.enqueue(NOTICE, 300);
    assertEquals(List.of(100L, 200L, 300L), times(queue.active(300)));

    queue.enqueue(NOTICE, 400);

    assertEquals(List.of(200L, 300L, 400L), times(queue.active(400)));
  }

  @Test
  void eachNoticeExpiresExactlyTwoSecondsAfterItsOwnArrival() {
    ItemPickupPopupQueue queue = new ItemPickupPopupQueue();
    queue.enqueue(NOTICE, 100);
    queue.enqueue(NOTICE, 500);

    assertEquals(2, queue.active(2099).size());
    assertEquals(List.of(500L), times(queue.active(2100)));
    assertEquals(1, queue.active(2499).size());
    assertTrue(queue.active(2500).isEmpty());
  }

  @Test
  void identicalPickupsHaveSeparateIdentitiesAndAreNotSilentlyMerged() {
    ItemPickupPopupQueue queue = new ItemPickupPopupQueue();
    queue.enqueue(NOTICE, 100);
    queue.enqueue(NOTICE, 100);

    assertEquals(2, queue.active(100).size());
    assertNotEquals(queue.active(100).getFirst().id(), queue.active(100).getLast().id());
  }

  @Test
  void clearingTheQueueDiscardsNoticesFromThePreviousLevel() {
    ItemPickupPopupQueue queue = new ItemPickupPopupQueue();
    queue.enqueue(NOTICE, 100);

    queue.clear();

    assertTrue(queue.active(100).isEmpty());
    queue.enqueue(NOTICE, 200);
    assertEquals(List.of(200L), times(queue.active(200)));
  }

  private List<Long> times(List<ItemPickupPopupQueue.Entry> entries) {
    return entries.stream().map(ItemPickupPopupQueue.Entry::receivedAt).toList();
  }
}
