package feature.inventory.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.utils.Scaling;
import engine.Entity;
import engine.Game;
import engine.components.PlayerComponent;
import engine.language.Localization;
import engine.language.Translation;
import engine.utils.FontSpec;
import engine.utils.Scene2dElementFactory;
import engine.utils.components.draw.animation.Animation;
import engine.utils.components.draw.animation.AnimationConfig;
import engine.utils.components.draw.animation.SpritesheetConfig;
import engine.utils.components.path.IPath;
import engine.utils.components.path.SimpleIPath;
import feature.components.UIComponent;
import feature.hud.UIUtils;
import feature.hud.dialogs.DialogContext;
import feature.hud.dialogs.DialogCreationException;
import feature.hud.dialogs.DialogFactory;
import feature.hud.dialogs.DialogType;
import feature.hud.dialogs.HeadlessDialogGroup;
import feature.systems.EventScheduler;

/** Sends targeted item-pickup feedback and builds its client-side HUD cards. */
public final class ItemPickupPopup {

  public static final long DISPLAY_DURATION_MS = 2000L;
  public static final String KEY_ITEM_NAME = "pickup.itemName";
  public static final String KEY_IMAGE_PATH = "pickup.imagePath";
  public static final String KEY_IMAGE_REGION = "pickup.imageRegion";
  public static final String KEY_AMOUNT = "pickup.amount";
  public static final String KEY_INVENTORY_FULL = "pickup.inventoryFull";

  private static final Translation TRANS = new Translation("inventory.pickup");
  private static final float FADE_IN_SECONDS = 0.12f;
  private static final float FADE_OUT_SECONDS = 0.3f;
  private static final Color SUCCESS_COLOR = new Color(0.12f, 0.38f, 0.22f, 1f);
  private static final Color FULL_COLOR = new Color(0.65f, 0.16f, 0.12f, 1f);

  private ItemPickupPopup() {}

  /**
   * Shows feedback only to the player who attempted to collect a world item.
   *
   * <p>The existing dialog transport delivers the immutable display data to the correct client. No
   * graphics are accessed on the sending server. The raw name is translated by the client.
   *
   * @param collector entity attempting to collect the item
   * @param itemName item name or translation key, without a stack-size prefix
   * @param icon inventory animation, or null to use the missing-texture icon
   * @param amount amount actually transferred to the inventory
   * @param inventoryFull whether some or all of the offered stack could not be collected
   */
  public static void show(
      Entity collector, String itemName, Animation icon, int amount, boolean inventoryFull) {
    if (!collector.isPresent(PlayerComponent.class) || (amount <= 0 && !inventoryFull)) return;

    String imagePath =
        icon == null
            ? Animation.MISSING_TEXTURE_PATH.pathString()
            : icon.sourcePath()
                .map(IPath::pathString)
                .orElse(Animation.MISSING_TEXTURE_PATH.pathString());
    int[] region = new int[4];
    if (icon != null) {
      icon.getConfig()
          .config()
          .ifPresent(
              sheet -> {
                region[0] = sheet.x();
                region[1] = sheet.y();
                region[2] = sheet.spriteWidth();
                region[3] = sheet.spriteHeight();
              });
    }
    DialogContext context =
        DialogContext.builder()
            .type(DialogType.DefaultTypes.ITEM_PICKUP_POPUP)
            .center(false)
            .put(KEY_ITEM_NAME, itemName == null ? "" : itemName)
            .put(KEY_IMAGE_PATH, imagePath)
            .put(KEY_IMAGE_REGION, region)
            .put(KEY_AMOUNT, amount)
            .put(KEY_INVENTORY_FULL, inventoryFull)
            .build();
    UIComponent ui = DialogFactory.show(context, false, false, collector.id());
    EventScheduler.scheduleAction(() -> UIUtils.closeDialog(ui, true), DISPLAY_DURATION_MS);
  }

  /**
   * Receives a transported notification without creating a blocking dialog.
   *
   * @param context immutable pickup display data
   * @return graphics-free transport placeholder; the local popup system owns visible cards
   */
  public static Group build(DialogContext context) {
    Notice notice = Notice.from(context);
    if (!Game.isHeadless()) {
      Game.system(ItemPickupPopupSystem.class, system -> system.enqueue(notice));
    }
    Group placeholder = new HeadlessDialogGroup("Item pickup", notice.itemName());
    placeholder.setTouchable(Touchable.disabled);
    return placeholder;
  }

  static Group buildCard(Notice notice) {
    String itemName =
        notice.itemName().isBlank()
            ? TRANS.text("unknown_item")
            : Localization.getInstance().getCurrentTranslator().translate(notice.itemName());
    String headline =
        notice.amount() > 0 ? "+" + notice.amount() + " " + itemName : TRANS.text("inventory_full");

    Table card = new Table(UIUtils.defaultSkin());
    card.setBackground("window_background_big");
    card.pad(10f);
    card.setTouchable(Touchable.disabled);

    AnimationConfig config = new AnimationConfig();
    if (notice.iconWidth() > 0 && notice.iconHeight() > 0) {
      config.config(
          new SpritesheetConfig(
              notice.iconX(), notice.iconY(), 1, 1, notice.iconWidth(), notice.iconHeight()));
    }
    Image icon = new Image(new Animation(new SimpleIPath(notice.imagePath()), config).getSprite());
    icon.setScaling(Scaling.fit);
    Label title =
        Scene2dElementFactory.createLabel(
            headline,
            FontSpec.of(
                "fonts/Roboto-Bold.ttf", 18, notice.amount() > 0 ? SUCCESS_COLOR : FULL_COLOR));
    title.setWrap(true);
    Table text = new Table();
    text.add(title).growX().minWidth(0).left().row();
    if (notice.inventoryFull()) {
      String subtitle = notice.amount() > 0 ? TRANS.text("inventory_full") : itemName;
      Label detail =
          Scene2dElementFactory.createLabel(
              subtitle, FontSpec.of("fonts/Roboto-Regular.ttf", 14, FULL_COLOR));
      detail.setWrap(true);
      text.add(detail).growX().minWidth(0).left().padTop(3f).row();
    }
    card.add(icon).size(36f).padRight(10f);
    card.add(text).growX().minWidth(0).left();
    card.getColor().a = 0f;
    card.addAction(
        Actions.sequence(
            Actions.fadeIn(FADE_IN_SECONDS),
            Actions.delay(DISPLAY_DURATION_MS / 1000f - FADE_IN_SECONDS - FADE_OUT_SECONDS),
            Actions.fadeOut(FADE_OUT_SECONDS)));
    return card;
  }

  record Notice(
      String itemName,
      String imagePath,
      int iconX,
      int iconY,
      int iconWidth,
      int iconHeight,
      int amount,
      boolean inventoryFull) {

    static Notice from(DialogContext context) {
      int[] region = context.require(KEY_IMAGE_REGION, int[].class);
      int amount = context.require(KEY_AMOUNT, Integer.class);
      if (region.length != 4 || amount < 0) {
        throw new DialogCreationException("Invalid pickup display data");
      }
      return new Notice(
          context.require(KEY_ITEM_NAME, String.class),
          context.require(KEY_IMAGE_PATH, String.class),
          region[0],
          region[1],
          region[2],
          region[3],
          amount,
          context.require(KEY_INVENTORY_FULL, Boolean.class));
    }
  }
}
