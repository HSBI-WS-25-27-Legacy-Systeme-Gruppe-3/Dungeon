package feature.systems;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import engine.Entity;
import engine.Game;
import feature.components.LeverComponent;
import feature.utils.ICommand;
import feature.utils.IEntityCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import testingUtils.CleanGame;

/** Regression and control tests for the lifecycle of lever states. */
@CleanGame
public class LeverSystemTest {

  private final LeverSystem system = new LeverSystem();

  @BeforeEach
  void setUp() {
    Game.add(system);
  }

  private static Entity addLever(LeverComponent component) {
    Entity entity = new Entity();
    entity.add(component);
    Game.add(entity);
    return entity;
  }

  /**
   * Only actual state changes execute or undo the command.
   *
   * @param initiallyOn the initial state of the lever
   */
  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void commandRunsOnlyWhenStateChanges(boolean initiallyOn) {
    ICommand command = mock(ICommand.class);
    LeverComponent component = new LeverComponent(initiallyOn, command);
    addLever(component);

    system.execute();
    system.execute();
    verifyNoInteractions(command);

    component.toggle();
    system.execute();
    system.execute();

    if (initiallyOn) verify(command).undo();
    else verify(command).execute();
    verifyNoMoreInteractions(command);

    component.toggle();
    system.execute();
    system.execute();

    if (initiallyOn) verify(command).execute();
    else verify(command).undo();
    verifyNoMoreInteractions(command);
  }

  /**
   * Re-adding a lever records its current state without executing an old transition.
   *
   * @param initiallyOn the initial state of the lever
   */
  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void removedLeverStartsWithFreshState(boolean initiallyOn) {
    ICommand command = mock(ICommand.class);
    LeverComponent component = new LeverComponent(initiallyOn, command);
    Entity lever = addLever(component);
    system.execute();

    // Remove and re-add the same entity without a system tick in between.
    Game.remove(lever);
    component.toggle();
    Game.add(lever);
    system.execute();
    system.execute();
    verifyNoInteractions(command);

    component.toggle();
    system.execute();
    if (initiallyOn) verify(command).execute();
    else verify(command).undo();
    verifyNoMoreInteractions(command);
  }

  /** Removing just the lever component also clears the cached state. */
  @Test
  void removedComponentStartsWithFreshState() {
    ICommand command = mock(ICommand.class);
    LeverComponent component = new LeverComponent(false, command);
    Entity lever = addLever(component);
    system.execute();

    assertTrue(lever.remove(LeverComponent.class));
    component.toggle();
    lever.add(component);
    system.execute();
    verifyNoInteractions(command);

    component.toggle();
    system.execute();
    verify(command).undo();
    verifyNoMoreInteractions(command);
  }

  /** A replacement component must not inherit the previous component's cached state. */
  @Test
  void replacedComponentStartsWithFreshState() {
    ICommand previousCommand = mock(ICommand.class);
    ICommand newCommand = mock(ICommand.class);
    Entity lever = addLever(new LeverComponent(false, previousCommand));
    system.execute();

    LeverComponent replacement = new LeverComponent(true, newCommand);
    lever.add(replacement);
    system.execute();
    verifyNoInteractions(previousCommand, newCommand);

    replacement.toggle();
    system.execute();
    verify(newCommand).undo();
    verifyNoMoreInteractions(previousCommand, newCommand);
  }

  /** A lever removed by another lever must not restore its cached state. */
  @Test
  void leverRemovedByAnotherLeverDuringTickStartsWithFreshState() {
    IEntityCommand command = mock(IEntityCommand.class);
    LeverComponent firstComponent = new LeverComponent(false, command);
    LeverComponent secondComponent = new LeverComponent(false, command);
    Entity first = addLever(firstComponent);
    Entity second = addLever(secondComponent);

    doAnswer(
            invocation -> {
              Game.remove(second);
              return null;
            })
        .when(command)
        .execute(first);

    doAnswer(
            invocation -> {
              Game.remove(first);
              return null;
            })
        .when(command)
        .execute(second);

    system.execute();

    firstComponent.toggle();
    secondComponent.toggle();
    system.execute();

    assertTrue(Game.existInGame(first) != Game.existInGame(second));

    boolean firstSurvived = Game.existInGame(first);
    Entity removed = firstSurvived ? second : first;
    LeverComponent removedComponent = firstSurvived ? secondComponent : firstComponent;

    verify(command).execute(firstSurvived ? first : second);

    removedComponent.toggle();
    Game.add(removed);
    system.execute();

    verifyNoMoreInteractions(command);
  }

  /** Removing one lever must not reset the state of another lever. */
  @Test
  void removalDoesNotResetOtherLevers() {
    ICommand removedCommand = mock(ICommand.class);
    ICommand remainingCommand = mock(ICommand.class);
    LeverComponent removedComponent = new LeverComponent(false, removedCommand);
    LeverComponent remainingComponent = new LeverComponent(false, remainingCommand);
    Entity removed = addLever(removedComponent);
    addLever(remainingComponent);
    system.execute();

    Game.remove(removed);
    removedComponent.toggle();
    Game.add(removed);
    remainingComponent.toggle();
    system.execute();

    verifyNoInteractions(removedCommand);
    verify(remainingCommand).execute();
    verifyNoMoreInteractions(remainingCommand);
  }

  /** A command that removes its own lever must not restore its deleted cached state. */
  @Test
  void commandRemovingOwnLeverDoesNotRestoreCachedState() {
    IEntityCommand command = mock(IEntityCommand.class);
    LeverComponent component = new LeverComponent(false, command);
    Entity lever = addLever(component);
    doAnswer(
            invocation -> {
              Game.remove(lever);
              return null;
            })
        .when(command)
        .execute(lever);
    system.execute();

    component.toggle();
    system.execute();
    verify(command).execute(lever);

    component.toggle();
    Game.add(lever);
    system.execute();
    verifyNoMoreInteractions(command);
  }
}
