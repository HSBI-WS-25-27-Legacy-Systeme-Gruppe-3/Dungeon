package feature.inventory.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.utils.TimeUtils;
import engine.Entity;
import engine.Game;
import engine.System;
import engine.components.PlayerComponent;
import engine.game.ECSManagement;
import engine.game.PreRunConfiguration;
import engine.level.elements.ILevel;
import engine.network.server.DialogTracker;
import engine.resources.MutableRes;
import feature.components.UIComponent;
import feature.hud.dialogs.DialogContext;
import feature.hud.dialogs.DialogFactory;
import feature.hud.dialogs.DialogType;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import testingUtils.CleanGame;
import testingUtils.MockNetworkHandler;

/** Exercises passive cards through the real ECS pause and entity lifecycle without graphics. */
@CleanGame
class ItemPickupPopupSystemTest {

  private static final ItemPickupPopup.Notice NOTICE =
      new ItemPickupPopup.Notice("Arrow", "arrow.png", 0, 0, 0, 0, 5, false);

  private final AtomicLong now = new AtomicLong();
  private final AtomicReference<Stage> stage = new AtomicReference<>();
  private final Group stageRoot = new Group();
  private final List<Group> builtCards = new ArrayList<>();
  private final MutableRes<ILevel> level = new MutableRes<>(mock(ILevel.class));
  private MockedStatic<Game> game;
  private MockedStatic<TimeUtils> clock;
  private MockedStatic<ItemPickupPopup> renderer;
  private Entity player;
  private ItemPickupPopupSystem popups;
  private boolean previousMultiplayer;
  private boolean previousServer;

  @BeforeAll
  static void registerTestDialog() {
    DialogFactory.register(TestDialog.TEST, ignored -> new Group());
  }

  @BeforeEach
  void setUp() {
    previousMultiplayer = PreRunConfiguration.multiplayerEnabled();
    previousServer = PreRunConfiguration.isNetworkServer();
    PreRunConfiguration.multiplayerEnabled(false);
    PreRunConfiguration.isNetworkServer(true);
    MockNetworkHandler.useLocalNetworkHandler();
    player = new Entity("local-player");
    player.add(new PlayerComponent());
    Game.add(player);
    stage.set(stage(stageRoot));
    game = mockStatic(Game.class, CALLS_REAL_METHODS);
    game.when(Game::isHeadless).thenReturn(false);
    game.when(Game::stage).thenAnswer(ignored -> Optional.ofNullable(stage.get()));
    game.when(Game::player).thenReturn(Optional.of(player));
    clock = mockStatic(TimeUtils.class, CALLS_REAL_METHODS);
    clock.when(TimeUtils::millis).thenAnswer(ignored -> now.get());
    renderer = mockStatic(ItemPickupPopup.class);
    renderer
        .when(() -> ItemPickupPopup.buildCard(any()))
        .thenAnswer(
            ignored -> {
              Group card = new Group();
              card.setSize(360, 64);
              builtCards.add(card);
              return card;
            });
    Game.add(Game.hud());
    Game.hud().dialogsSuppressed(false);
    popups = new ItemPickupPopupSystem(level);
    Game.add(popups);
  }

  @AfterEach
  void restoreMocksAndConfiguration() {
    Game.hud().dialogsSuppressed(false);
    renderer.close();
    clock.close();
    game.close();
    DialogTracker.instance().clear();
    PreRunConfiguration.multiplayerEnabled(previousMultiplayer);
    PreRunConfiguration.isNetworkServer(previousServer);
    MockNetworkHandler.useLocalNetworkHandler();
  }

  @Test
  void firstFrameKeepsTheThreeMostRecentCardsAndTheyCannotCaptureInput() {
    for (int i = 0; i < 4; i++) popups.enqueue(NOTICE);

    popups.execute();

    assertEquals(3, builtCards.size());
    assertEquals(1, stageRoot.getChildren().size);
    Group stack = (Group) stageRoot.getChildren().first();
    assertEquals(3, stack.getChildren().size);
    assertEquals(Touchable.disabled, stack.getTouchable());
    assertNull(stack.hit(10, 10, true));
  }

  @Test
  void expiryRemovesCardsAndTheirContainerWithoutAnotherPickup() {
    popups.enqueue(NOTICE);
    popups.execute();

    now.set(1999);
    popups.execute();
    assertFalse(stageRoot.getChildren().isEmpty());

    now.set(2000);
    popups.execute();
    assertTrue(stageRoot.getChildren().isEmpty());
    assertNull(builtCards.getFirst().getParent());
  }

  @Test
  void pausingGameplayDoesNotStopNotificationExpiry() {
    System gameplay = new PausableSystem();
    Game.add(gameplay);
    Entity dialogOwner = Entity.createLocalEntity("pausing-dialog");
    DialogContext context = DialogContext.builder().type(TestDialog.TEST).build();
    context.owner(dialogOwner.id());
    dialogOwner.add(new UIComponent(context, true, false));
    Game.add(dialogOwner);
    popups.enqueue(NOTICE);

    ECSManagement.executeOneTick(System.AuthoritativeSide.BOTH);
    assertFalse(gameplay.isRunning());
    assertTrue(popups.isRunning());
    assertTrue(builtCards.getFirst().hasParent());

    now.set(2000);
    ECSManagement.executeOneTick(System.AuthoritativeSide.BOTH);
    assertNull(builtCards.getFirst().getParent());
    assertFalse(gameplay.isRunning());
  }

  @Test
  void aNewLevelDiscardsOldCardsWithoutDroppingItsFirstNewNotice() {
    popups.enqueue(NOTICE);
    popups.execute();
    Group old = builtCards.getFirst();

    level.set(mock(ILevel.class));
    popups.enqueue(NOTICE);
    popups.execute();

    assertNull(old.getParent());
    assertEquals(2, builtCards.size());
    assertTrue(builtCards.getLast().hasParent());
    assertEquals(1, ((Group) stageRoot.getChildren().first()).getChildren().size);
  }

  @Test
  void replacingTheStageClearsOldActorsAndAllowsNewNotifications() {
    popups.enqueue(NOTICE);
    popups.execute();
    Group nextRoot = new Group();

    stage.set(stage(nextRoot));
    popups.execute();

    assertTrue(stageRoot.getChildren().isEmpty());
    assertTrue(nextRoot.getChildren().isEmpty());
    popups.enqueue(NOTICE);
    popups.execute();
    assertEquals(1, nextRoot.getChildren().size);
  }

  @Test
  void losingTheLocalPlayerDiscardsPendingAndVisibleNotices() {
    popups.enqueue(NOTICE);
    popups.execute();

    game.when(Game::player).thenReturn(Optional.empty());
    popups.execute();
    assertTrue(stageRoot.getChildren().isEmpty());

    game.when(Game::player).thenReturn(Optional.of(player));
    popups.execute();
    assertTrue(stageRoot.getChildren().isEmpty());
  }

  @Test
  void removingTheSystemDetachesItsStageActors() {
    popups.enqueue(NOTICE);
    popups.execute();

    Game.remove(ItemPickupPopupSystem.class);

    assertTrue(stageRoot.getChildren().isEmpty());
  }

  @Test
  void hiddenHudCardsStillExpireAndAreNotRestoredLater() {
    popups.enqueue(NOTICE);
    popups.execute();

    Game.hud().dialogsSuppressed(true);
    popups.execute();
    assertFalse(stageRoot.getChildren().first().isVisible());

    now.set(2000);
    popups.execute();
    Game.hud().dialogsSuppressed(false);
    popups.execute();
    assertTrue(stageRoot.getChildren().isEmpty());
  }

  private Stage stage(Group root) {
    Stage result = mock(Stage.class);
    when(result.getWidth()).thenReturn(1280f);
    when(result.getHeight()).thenReturn(720f);
    when(result.getActors()).thenReturn(root.getChildren());
    doAnswer(
            invocation -> {
              root.addActor(invocation.getArgument(0, Actor.class));
              return null;
            })
        .when(result)
        .addActor(any(Actor.class));
    return result;
  }

  private static final class PausableSystem extends System {
    private PausableSystem() {
      super(AuthoritativeSide.BOTH);
    }

    @Override
    public void execute() {}
  }

  private enum TestDialog implements DialogType {
    TEST;

    @Override
    public String type() {
      return "item-pickup-pause-test";
    }
  }
}
