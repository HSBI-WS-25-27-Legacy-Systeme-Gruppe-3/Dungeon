package feature.components;

import com.badlogic.gdx.graphics.Color;
import engine.Component;

/**
 * A component representing a stamina pool for an entity.
 *
 * <p>Delegates resource management to a ResourcePool while providing stamina-specific display
 * properties.
 */
public class StaminaComponent implements Component, BarDisplayable {

  private static final Color BAR_COLOR = new Color(0.98f, 0.62f, 0.16f, 1f);

  /** The resource pool managing stamina values. */
  private final ResourcePool resourcePool;

  /**
   * Creates a new stamina component.
   *
   * @param maxAmount the maximum stamina capacity
   * @param currentAmount the initial stamina amount
   * @param restorePerSecond the stamina restored per second
   */
  public StaminaComponent(float maxAmount, float currentAmount, float restorePerSecond) {
    this.resourcePool = new ResourcePool(maxAmount, currentAmount, restorePerSecond);
  }

  /**
   * Returns the maximum stamina capacity.
   *
   * @return the maximum stamina amount
   */
  public float maxAmount() {
    return resourcePool.maxAmount();
  }

  /**
   * Returns the current stamina amount.
   *
   * @return the available stamina
   */
  public float currentAmount() {
    return resourcePool.currentAmount();
  }

  /**
   * Sets the maximum stamina capacity and caps the current amount.
   *
   * @param maxAmount the new maximum amount
   */
  public void maxAmount(float maxAmount) {
    resourcePool.maxAmount(maxAmount);
  }

  /**
   * Sets the current stamina amount without exceeding the maximum.
   *
   * @param currentAmount the new current amount
   */
  public void currentAmount(float currentAmount) {
    resourcePool.currentAmount(currentAmount);
  }

  /**
   * Increases the maximum stamina capacity.
   *
   * @param amount the amount to increase
   */
  public void increaseMaxAmount(float amount) {
    resourcePool.increaseMaxAmount(amount);
  }

  /**
   * Decreases the maximum stamina capacity without falling below zero.
   *
   * @param amount the amount to decrease
   */
  public void decreaseMaxAmount(float amount) {
    resourcePool.decreaseMaxAmount(amount);
  }

  /**
   * Consumes stamina if the amount is non-negative and enough stamina is available.
   *
   * @param amount the amount to consume
   * @return true if consumption was successful
   */
  public boolean consume(float amount) {
    return resourcePool.consume(amount);
  }

  /**
   * Restores stamina without exceeding the maximum capacity.
   *
   * @param amount the amount to restore
   */
  public void restore(float amount) {
    resourcePool.restore(amount);
  }

  /**
   * Returns the stamina restoration rate.
   *
   * @return the amount restored per second
   */
  public float restorePerSecond() {
    return resourcePool.restorePerSecond();
  }

  /**
   * Sets the stamina restoration rate.
   *
   * @param restorePerSecond the new restoration rate
   */
  public void restorePerSecond(float restorePerSecond) {
    resourcePool.restorePerSecond(restorePerSecond);
  }

  @Override
  public float current() {
    return currentAmount();
  }

  @Override
  public float max() {
    return maxAmount();
  }

  @Override
  public Color barColor() {
    return BAR_COLOR;
  }

  @Override
  public int barPriority() {
    return 2;
  }
}
