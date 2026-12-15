package feature.components;

import com.badlogic.gdx.graphics.Color;
import engine.Component;

/**
 * A component representing a mana pool for an entity.
 *
 * <p>Delegates resource management to a ResourcePool while providing mana-specific display
 * properties.
 */
public class ManaComponent implements Component, BarDisplayable {

  private static final Color BAR_COLOR = new Color(0.24f, 0.5f, 1f, 1f);

  /** The resource pool managing mana values. */
  private final ResourcePool resourcePool;

  /**
   * Creates a new mana component.
   *
   * @param maxAmount the maximum mana capacity
   * @param currentAmount the initial mana amount
   * @param restorePerSecond the mana restored per second
   */
  public ManaComponent(float maxAmount, float currentAmount, float restorePerSecond) {
    this.resourcePool = new ResourcePool(maxAmount, currentAmount, restorePerSecond);
  }

  /**
   * Returns the maximum mana capacity.
   *
   * @return the maximum mana amount
   */
  public float maxAmount() {
    return resourcePool.maxAmount();
  }

  /**
   * Returns the current mana amount.
   *
   * @return the available mana
   */
  public float currentAmount() {
    return resourcePool.currentAmount();
  }

  /**
   * Sets the maximum mana capacity and caps the current amount.
   *
   * @param maxAmount the new maximum amount
   */
  public void maxAmount(float maxAmount) {
    resourcePool.maxAmount(maxAmount);
  }

  /**
   * Sets the current mana amount without exceeding the maximum.
   *
   * @param currentAmount the new current amount
   */
  public void currentAmount(float currentAmount) {
    resourcePool.currentAmount(currentAmount);
  }

  /**
   * Increases the maximum mana capacity.
   *
   * @param amount the amount to increase
   */
  public void increaseMaxAmount(float amount) {
    resourcePool.increaseMaxAmount(amount);
  }

  /**
   * Decreases the maximum mana capacity without falling below zero.
   *
   * @param amount the amount to decrease
   */
  public void decreaseMaxAmount(float amount) {
    resourcePool.decreaseMaxAmount(amount);
  }

  /**
   * Consumes mana if the amount is non-negative and enough mana is available.
   *
   * @param amount the amount to consume
   * @return true if consumption was successful
   */
  public boolean consume(float amount) {
    return resourcePool.consume(amount);
  }

  /**
   * Restores mana without exceeding the maximum capacity.
   *
   * @param amount the amount to restore
   */
  public void restore(float amount) {
    resourcePool.restore(amount);
  }

  /**
   * Returns the mana restoration rate.
   *
   * @return the amount restored per second
   */
  public float restorePerSecond() {
    return resourcePool.restorePerSecond();
  }

  /**
   * Sets the mana restoration rate.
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
    return 1;
  }
}
