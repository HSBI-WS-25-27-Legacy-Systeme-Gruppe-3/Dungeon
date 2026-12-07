package feature.inventory.ui;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.TimeUtils;
import engine.Entity;
import engine.Game;
import engine.System;
import engine.components.PlayerComponent;
import engine.level.elements.ILevel;
import engine.resources.Changes;
import engine.resources.Res;
import engine.resources.Resources;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Displays up to three passive pickup cards on the collecting player's client. */
public final class ItemPickupPopupSystem extends System {

  private final ItemPickupPopupQueue queue = new ItemPickupPopupQueue();
  private final Map<Long, Group> cards = new HashMap<>();
  private final Changes levelChanges;
  private boolean levelObserved;
  private Table stack;
  private Stage currentStage;
  private Entity currentPlayer;
  private List<Long> visibleIds = List.of();

  /** Creates the client-side pickup display for the game's current level. */
  public ItemPickupPopupSystem() {
    this(Resources.level());
  }

  /**
   * Creates the display with a level handle supplied by the caller.
   *
   * @param level handle used to clear notices when the active level changes
   */
  ItemPickupPopupSystem(Res<ILevel> level) {
    super(AuthoritativeSide.CLIENT, PlayerComponent.class);
    levelChanges = Changes.of(level);
    onEntityRemove =
        entity -> {
          if (entity == currentPlayer) clear();
        };
  }

  /** Pickup notices expire even while a pausing dialog is open. */
  @Override
  public void stop() {}

  void enqueue(ItemPickupPopup.Notice notice) {
    checkLevel();
    queue.enqueue(notice, TimeUtils.millis());
  }

  @Override
  public void execute() {
    checkLevel();
    Stage stage = Game.stage().orElse(null);
    Entity player = Game.player().orElse(null);
    if (Game.isHeadless() || stage == null || player == null) {
      clear();
      return;
    }
    if ((currentStage != null && currentStage != stage)
        || (currentPlayer != null && currentPlayer != player)) {
      clear();
    }
    currentStage = stage;
    currentPlayer = player;

    List<ItemPickupPopupQueue.Entry> active = queue.active(TimeUtils.millis());
    if (active.isEmpty()) {
      removeCards();
      return;
    }
    List<Long> ids = active.stream().map(ItemPickupPopupQueue.Entry::id).toList();
    if (!ids.equals(visibleIds)) {
      rebuild(active, ids, stage);
    }
    float width = Math.max(100f, Math.min(360f, stage.getWidth() - 32f));
    stack.getCells().forEach(cell -> cell.width(width));
    stack.pack();
    stack.setPosition(stage.getWidth() - 16f, 110f, Align.bottomRight);
    stack.setVisible(!Game.hud().dialogsSuppressed());
    stack.toFront();
  }

  private void rebuild(List<ItemPickupPopupQueue.Entry> entries, List<Long> ids, Stage stage) {
    cards
        .entrySet()
        .removeIf(
            entry -> {
              if (ids.contains(entry.getKey())) return false;
              entry.getValue().remove();
              return true;
            });
    if (stack == null) {
      stack = new Table();
      stack.setName("item-pickup-notifications");
      stack.setTouchable(Touchable.disabled);
      stage.addActor(stack);
    }
    stack.clearChildren();
    for (ItemPickupPopupQueue.Entry entry : entries) {
      Group card =
          cards.computeIfAbsent(entry.id(), ignored -> ItemPickupPopup.buildCard(entry.notice()));
      stack.add(card).width(360f).padBottom(6f).row();
    }
    visibleIds = ids;
  }

  private void checkLevel() {
    if (levelChanges.changedSinceLastCheck() && levelObserved) clear();
    levelObserved = true;
  }

  private void clear() {
    queue.clear();
    removeCards();
    currentStage = null;
    currentPlayer = null;
  }

  private void removeCards() {
    cards.values().forEach(Group::remove);
    cards.clear();
    visibleIds = List.of();
    if (stack != null) {
      stack.remove();
      stack = null;
    }
  }
}
