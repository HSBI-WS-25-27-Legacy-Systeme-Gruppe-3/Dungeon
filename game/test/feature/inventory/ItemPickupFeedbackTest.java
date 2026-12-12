package feature.inventory;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import com.badlogic.gdx.utils.TimeUtils;
import engine.Entity;
import engine.Game;
import engine.components.PlayerComponent;
import engine.game.PreRunConfiguration;
import engine.network.codec.converters.s2c.DialogShowConverter;
import engine.network.messages.s2c.DialogShowMessage;
import engine.utils.components.draw.animation.Animation;
import engine.utils.components.draw.animation.AnimationConfig;
import engine.utils.components.draw.animation.SpritesheetConfig;
import engine.utils.components.path.SimpleIPath;
import feature.components.InventoryComponent;
import feature.components.ItemComponent;
import feature.components.UIComponent;
import feature.hud.dialogs.DialogContext;
import feature.hud.dialogs.DialogType;
import feature.inventory.items.ItemKey;
import feature.inventory.items.ItemWoodenArrow;
import feature.inventory.ui.ItemPickupPopup;
import feature.systems.EventScheduler;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import testingUtils.CleanGame;
import testingUtils.MockNetworkHandler;

/** Exercises pickup feedback against real inventory stacking and the existing dialog transport. */
@CleanGame
class ItemPickupFeedbackTest {

  private Entity collector;
  private InventoryComponent inventory;
  private boolean previousMultiplayer;
  private boolean previousServer;

  @BeforeEach
  void setUp() {
    previousMultiplayer = PreRunConfiguration.multiplayerEnabled();
    previousServer = PreRunConfiguration.isNetworkServer();
    PreRunConfiguration.multiplayerEnabled(false);
    PreRunConfiguration.isNetworkServer(true);
    MockNetworkHandler.useLocalNetworkHandler();
    EventScheduler.clear();
    collector = new Entity("collector");
    inventory = new InventoryComponent(1);
    collector.add(new PlayerComponent());
    collector.add(inventory);
    Game.add(collector);
  }

  @AfterEach
  void restoreConfiguration() {
    EventScheduler.clear();
    PreRunConfiguration.multiplayerEnabled(previousMultiplayer);
    PreRunConfiguration.isNetworkServer(previousServer);
    MockNetworkHandler.useLocalNetworkHandler();
  }

  @Test
  void successfulPickupShowsTheCollectedAmountOnlyToItsCollector() {
    Item item = new ItemWoodenArrow(5);
    Entity worldItem = worldItem(item);

    assertTrue(item.collect(worldItem, collector));

    assertEquals(5, inventory.count(ItemWoodenArrow.class));
    assertTrue(Game.findEntityById(worldItem.id()).isEmpty());
    UIComponent ui = notifications().getFirst();
    assertEquals(1, notifications().size());
    assertArrayEquals(new int[] {collector.id()}, ui.targetEntityIds());
    assertFalse(ui.willPauseGame());
    assertFalse(ui.canBeClosed());
    assertEquals(DialogType.DefaultTypes.ITEM_PICKUP_POPUP, ui.dialogContext().dialogType());
    assertEquals(
        "Wooden Arrow", ui.dialogContext().require(ItemPickupPopup.KEY_ITEM_NAME, String.class));
    assertEquals(5, amount(ui));
    assertFalse(full(ui));
  }

  @Test
  void fillingAnExistingStackReportsTheOfferedAmountEvenAfterItsStackBecomesZero() {
    assertTrue(inventory.add(new ItemWoodenArrow(10)));
    Item item = new ItemWoodenArrow(5);
    Entity worldItem = worldItem(item);

    assertTrue(item.collect(worldItem, collector));

    assertEquals(0, item.stackSize());
    assertEquals(15, inventory.count(ItemWoodenArrow.class));
    assertEquals(5, amount(notifications().getFirst()));
    assertFalse(full(notifications().getFirst()));
    assertTrue(Game.findEntityById(worldItem.id()).isEmpty());
  }

  @Test
  void aFullInventoryShowsTheFailureAndPreservesTheWorldItem() {
    assertTrue(inventory.add(new ItemKey()));
    Item item = new ItemWoodenArrow(5);
    Entity worldItem = worldItem(item);

    assertFalse(item.collect(worldItem, collector));

    assertTrue(Game.findEntityById(worldItem.id()).isPresent());
    assertEquals(5, item.stackSize());
    assertEquals(0, amount(notifications().getFirst()));
    assertTrue(full(notifications().getFirst()));
  }

  @Test
  void partialPickupReportsOnlyTheTransferredAmountAndKeepsTheRemainder() {
    assertTrue(inventory.add(new ItemWoodenArrow(14)));
    Item item = new ItemWoodenArrow(5);
    Entity worldItem = worldItem(item);

    assertFalse(item.collect(worldItem, collector));

    assertEquals(16, inventory.count(ItemWoodenArrow.class));
    assertEquals(3, item.stackSize());
    assertTrue(Game.findEntityById(worldItem.id()).isPresent());
    List<UIComponent> partialFeedback = notifications();
    assertEquals(1, partialFeedback.size());
    UIComponent partialPickup = partialFeedback.getFirst();
    assertEquals(2, amount(partialPickup));
    assertTrue(full(partialPickup));

    inventory.get(0).orElseThrow().stackSize(10);
    assertTrue(item.collect(worldItem, collector));
    assertEquals(13, inventory.count(ItemWoodenArrow.class));
    assertTrue(Game.findEntityById(worldItem.id()).isEmpty());
    List<UIComponent> completeFeedback = notifications();
    assertEquals(2, completeFeedback.size());
    assertTrue(completeFeedback.contains(partialPickup));
    UIComponent completePickup =
        completeFeedback.stream().filter(ui -> ui != partialPickup).findFirst().orElseThrow();
    assertEquals(3, amount(completePickup));
    assertFalse(full(completePickup));
    assertEquals(2, amount(partialPickup));
    assertTrue(full(partialPickup));
  }

  @Test
  void missingInventoryIsNotReportedAsAFullInventory() {
    collector.remove(InventoryComponent.class);
    Item item = new ItemWoodenArrow(5);
    Entity worldItem = worldItem(item);

    assertFalse(item.collect(worldItem, collector));

    assertTrue(notifications().isEmpty());
    assertTrue(Game.findEntityById(worldItem.id()).isPresent());
  }

  @Test
  void collectingForANonPlayerDoesNotCreateANotification() {
    collector.remove(PlayerComponent.class);
    Item item = new ItemWoodenArrow(5);

    assertTrue(item.collect(worldItem(item), collector));

    assertTrue(notifications().isEmpty());
  }

  @Test
  void directlyAddingStartingItemsDoesNotCreatePickupFeedback() {
    assertTrue(inventory.add(new ItemWoodenArrow(5)));

    assertTrue(notifications().isEmpty());
  }

  @Test
  void anEmptyWorldStackDoesNotDisplayAZeroAmount() {
    Item item = new ItemWoodenArrow(0);

    item.collect(worldItem(item), collector);

    assertTrue(notifications().isEmpty());
  }

  @Test
  void iconRegionAndUntranslatedNameSurviveTheNetworkRoundTrip() {
    Animation icon =
        new Animation(
            new SimpleIPath("spritesheets/FD_Dungeon_Free.png"),
            new AnimationConfig(new SpritesheetConfig(32, 48, 2, 3, 16, 24)));
    Item item = new Item("items.example", "description", icon);
    assertTrue(item.collect(worldItem(item), collector));
    DialogContext original = notifications().getFirst().dialogContext();
    DialogShowConverter converter = new DialogShowConverter();

    DialogContext received =
        converter.fromProto(converter.toProto(new DialogShowMessage(original, false))).context();

    assertEquals(DialogType.DefaultTypes.ITEM_PICKUP_POPUP, received.dialogType());
    assertEquals("items.example", received.require(ItemPickupPopup.KEY_ITEM_NAME, String.class));
    assertEquals(
        "spritesheets/FD_Dungeon_Free.png",
        received.require(ItemPickupPopup.KEY_IMAGE_PATH, String.class));
    assertArrayEquals(
        new int[] {32, 48, 16, 24},
        received.require(ItemPickupPopup.KEY_IMAGE_REGION, int[].class));
    assertEquals(1, received.require(ItemPickupPopup.KEY_AMOUNT, Integer.class));
    assertFalse(received.require(ItemPickupPopup.KEY_INVENTORY_FULL, Boolean.class));
  }

  @Test
  void theTransportEntityIsRemovedAfterTwoSecondsWithoutUserConfirmation() {
    AtomicLong now = new AtomicLong();
    try (MockedStatic<TimeUtils> clock = mockStatic(TimeUtils.class, CALLS_REAL_METHODS)) {
      clock.when(TimeUtils::millis).thenAnswer(ignored -> now.get());
      Item item = new ItemWoodenArrow(5);
      item.collect(worldItem(item), collector);
      EventScheduler scheduler = new EventScheduler();

      now.set(ItemPickupPopup.DISPLAY_DURATION_MS - 1);
      scheduler.execute();
      assertEquals(1, notifications().size());

      now.set(ItemPickupPopup.DISPLAY_DURATION_MS);
      scheduler.execute();
      assertTrue(notifications().isEmpty());
    }
  }

  private Entity worldItem(Item item) {
    Entity entity = new Entity("world-item");
    entity.add(new ItemComponent(item));
    Game.add(entity);
    return entity;
  }

  private List<UIComponent> notifications() {
    return Game.entities()
        .flatMap(entity -> entity.fetch(UIComponent.class).stream())
        .filter(ui -> ui.dialogContext().dialogType() == DialogType.DefaultTypes.ITEM_PICKUP_POPUP)
        .toList();
  }

  private int amount(UIComponent ui) {
    return ui.dialogContext().require(ItemPickupPopup.KEY_AMOUNT, Integer.class);
  }

  private boolean full(UIComponent ui) {
    return ui.dialogContext().require(ItemPickupPopup.KEY_INVENTORY_FULL, Boolean.class);
  }
}
