package feature.systems;

import engine.Entity;
import engine.Game;
import engine.System;
import engine.components.DrawComponent;
import engine.utils.components.MissingComponentException;
import feature.components.LeverComponent;
import feature.entities.LeverFactory;
import feature.utils.ICommand;
import feature.utils.IEntityCommand;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The LeverSystem class is responsible for managing the state of levers in the game. It listens for
 * changes in the state of levers and executes the appropriate command when a lever is toggled.
 *
 * @see LeverFactory LeverFactory
 * @see LeverComponent LeverComponent
 * @see ICommand ICommand
 */
public class LeverSystem extends System {

  private final Map<Entity, Boolean> leverStates;

  /**
   * Constructs a new LeverSystem.
   *
   * @see LeverFactory LeverFactory
   * @see LeverComponent LeverComponent
   */
  public LeverSystem() {
    super(LeverComponent.class);
    this.leverStates = new HashMap<>();
    this.onEntityRemove = leverStates::remove;
  }

  /**
   * Clears the lever states.
   *
   * <p>This method is called when the level is changed to clean up the lever states. As those lever
   * states are not needed anymore.
   *
   * @see engine.Game#userOnLevelLoad(Consumer) onLevelLoad
   */
  public void clear() {
    leverStates.clear();
  }

  @Override
  public void execute() {
    filteredEntityStream()
        .forEach(
            leverEntity -> {
              // Skip entities that were removed earlier during this tick.
              if (Game.findEntityById(leverEntity.id()).orElse(null) != leverEntity
                  || !leverEntity.isPresent(LeverComponent.class)) {
                return;
              }
              LeverComponent leverComp =
                  leverEntity
                      .fetch(LeverComponent.class)
                      .orElseThrow(
                          () -> MissingComponentException.build(leverEntity, LeverComponent.class));

              Boolean oldState = leverStates.get(leverEntity);
              boolean newState = leverComp.isOn();

              if (oldState == null) {
                leverStates.put(leverEntity, newState);
                return;
              }
              if (oldState == newState) return;

              ICommand cmd = leverComp.command();
              if (newState) {
                if (cmd instanceof IEntityCommand c) c.execute(leverEntity);
                else cmd.execute();
              } else {
                if (cmd instanceof IEntityCommand c) c.undo(leverEntity);
                else cmd.undo();
              }

              leverEntity
                  .fetch(DrawComponent.class)
                  .ifPresent(d -> d.sendSignal(newState ? "on" : "off"));

              // A command may have removed the lever and its cached state during this tick.
              leverStates.replace(leverEntity, newState);
            });
  }
}
