package feature.questlog;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.Gdx;
import engine.Entity;
import engine.Game;
import engine.components.PlayerComponent;
import engine.network.messages.c2s.DialogResponseMessage;
import engine.network.messages.s2c.QuestLogStateMessage;
import engine.network.server.DialogTracker;
import feature.components.UIComponent;
import feature.hud.dialogs.DialogCallbackResolver;
import feature.hud.dialogs.DialogContextKeys;
import feature.hud.dialogs.DialogType;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import testingUtils.CleanGame;
import testingUtils.NetworkHandlerReset;
import testingUtils.PreRunConfigurationReset;

/** Tests the authoritative dialog lifecycle when a player creates a quest log note. */
@CleanGame
public class QuestLogNoteDialogTest {

  private static final String NOTES = "Notes";
  private static final String NEW_NOTE = "Remember the code.";
  private final PreRunConfigurationReset configurationReset = new PreRunConfigurationReset();
  private final NetworkHandlerReset networkReset = new NetworkHandlerReset();
  private QuestLogComponent questLog;
  private Entity player;

  @BeforeEach
  void setUp() {
    configurationReset.before();
    networkReset.before();
    Gdx.gl = null;
    Game.hud().dialogsSuppressed(false);
    Game.add(Game.hud());
    QuestLogUI.register();

    Entity questLogEntity = QuestLogUtil.initServerQuestLog();
    Game.add(questLogEntity);
    questLog = questLogEntity.fetch(QuestLogComponent.class).orElseThrow();
    questLog.add(NOTES, new QuestLogEntry("Existing entry", 0, false, "System", false));
    questLog.add("Tasks", new QuestLogEntry("Find the exit", 0, false, "System", false));
    questLog.overview("Tasks", List.of());

    player = new Entity("hero_Ada");
    player.add(new PlayerComponent(true, "Ada"));
    Game.add(player);
  }

  @AfterEach
  void tearDown() {
    Game.removeAllEntities();
    DialogTracker.instance().clear();
    QuestLogUtil.applyClientState(new QuestLogStateMessage(false, List.of()));
    networkReset.after();
    configurationReset.after();
  }

  /**
   * Saving a public or personal note reopens exactly one quest log with the new entry.
   *
   * @param onlyForCreator whether the new note is personal
   */
  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void submittingNoteReopensQuestLog(boolean onlyForCreator) {
    UIComponent original = openQuestLog();
    UIComponent input = openNoteInput(original, onlyForCreator);

    respond(input, DialogContextKeys.ON_CONFIRM, new DialogResponseMessage.StringValue(NEW_NOTE));

    List<QuestLogEntry> notes = questLog.get(NOTES);
    assertEquals(2, notes.size());
    QuestLogEntry saved =
        notes.stream().filter(QuestLogEntry::userCreated).findFirst().orElseThrow();
    assertEquals(NEW_NOTE, saved.text());
    assertEquals("Ada", saved.owner());
    assertEquals(onlyForCreator, saved.onlyForCreator());

    List<UIComponent> remaining = openDialogs();
    assertEquals(1, remaining.size(), "The refreshed quest log must stay open");
    UIComponent reopened = remaining.getFirst();
    assertEquals("QUEST_LOG", reopened.dialogContext().dialogType().type());
    assertNotEquals(original.dialogContext().dialogId(), reopened.dialogContext().dialogId());
    assertArrayEquals(new int[] {player.id()}, reopened.targetEntityIds());
    assertEquals(
        NOTES, reopened.dialogContext().find("questlog.selectedTab", String.class).orElseThrow());
    assertTrue(
        Arrays.asList(
                reopened.dialogContext().find("questlog.entryTexts", String[].class).orElseThrow())
            .contains(NEW_NOTE));
    assertEquals(-1, DialogTracker.instance().getEntityId(original.dialogContext().dialogId()));
    assertEquals(-1, DialogTracker.instance().getEntityId(input.dialogContext().dialogId()));
    assertTrue(Game.hud().hasOpenPausingUI(player));
  }

  /** Cancelling the input closes only that dialog and leaves the original quest log open. */
  @Test
  void cancellingNoteKeepsOriginalQuestLog() {
    UIComponent original = openQuestLog();
    UIComponent input = openNoteInput(original, false);

    respond(input, DialogContextKeys.ON_CANCEL, null);

    assertOriginalQuestLogRemains(original, input);
  }

  /** Blank input must not create a note or replace the original quest log. */
  @Test
  void blankNoteKeepsOriginalQuestLog() {
    UIComponent original = openQuestLog();
    UIComponent input = openNoteInput(original, false);

    respond(input, DialogContextKeys.ON_CONFIRM, new DialogResponseMessage.StringValue("   "));

    assertOriginalQuestLogRemains(original, input);
  }

  /** Unsupported payloads are ignored without closing the existing quest log. */
  @Test
  void unsupportedNotePayloadKeepsOriginalQuestLog() {
    UIComponent original = openQuestLog();
    UIComponent input = openNoteInput(original, false);

    respond(input, DialogContextKeys.ON_CONFIRM, new DialogResponseMessage.BoolValue(true));

    assertOriginalQuestLogRemains(original, input);
  }

  private UIComponent openQuestLog() {
    assertTrue(QuestLogUI.showQuestLogForPlayers(NOTES, player.id()));
    List<UIComponent> dialogs = openDialogs();
    assertEquals(1, dialogs.size());
    UIComponent original = dialogs.getFirst();
    assertEquals("QUEST_LOG", original.dialogContext().dialogType().type());
    return original;
  }

  private UIComponent openNoteInput(UIComponent original, boolean onlyForCreator) {
    respond(
        original,
        DialogContextKeys.ON_CONFIRM,
        new DialogResponseMessage.StringList(new String[] {NOTES, String.valueOf(onlyForCreator)}));

    List<UIComponent> dialogs = openDialogs();
    assertEquals(2, dialogs.size());
    UIComponent input =
        dialogs.stream()
            .filter(ui -> ui.dialogContext().dialogType() == DialogType.DefaultTypes.FREE_INPUT)
            .findFirst()
            .orElseThrow();
    assertArrayEquals(new int[] {player.id()}, input.targetEntityIds());
    assertTrue(input.willPauseGame());
    assertTrue(Game.hud().hasOpenPausingUI(player));
    return input;
  }

  private void assertOriginalQuestLogRemains(UIComponent original, UIComponent input) {
    assertEquals(1, questLog.get(NOTES).size());
    List<UIComponent> remaining = openDialogs();
    assertEquals(1, remaining.size());
    assertSame(original, remaining.getFirst());
    assertEquals(-1, DialogTracker.instance().getEntityId(input.dialogContext().dialogId()));
    assertTrue(Game.hud().hasOpenPausingUI(player));
  }

  private static List<UIComponent> openDialogs() {
    return Game.entities().flatMap(entity -> entity.fetch(UIComponent.class).stream()).toList();
  }

  private static void respond(
      UIComponent ui, String callbackKey, DialogResponseMessage.Payload payload) {
    DialogCallbackResolver.createButtonCallback(ui.dialogContext().dialogId(), callbackKey)
        .accept(payload);
  }
}
