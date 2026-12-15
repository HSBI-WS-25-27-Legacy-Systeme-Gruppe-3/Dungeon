package feature.components;

/** Manages the shared logic of a resource pool. */
final class ResourcePool {

  private float maxAmount;
  private float currentAmount;
  private float restorePerSecond;

  ResourcePool(float maxAmount, float currentAmount, float restorePerSecond) {
    this.maxAmount = maxAmount;
    this.currentAmount = Math.min(currentAmount, maxAmount);
    this.restorePerSecond = restorePerSecond;
  }

  float maxAmount() {
    return maxAmount;
  }

  float currentAmount() {
    return currentAmount;
  }

  void maxAmount(float maxAmount) {
    this.maxAmount = maxAmount;
    if (currentAmount > maxAmount) {
      currentAmount = maxAmount;
    }
  }

  void currentAmount(float currentAmount) {
    this.currentAmount = Math.min(currentAmount, maxAmount);
  }

  void increaseMaxAmount(float amount) {
    maxAmount(maxAmount + amount);
  }

  void decreaseMaxAmount(float amount) {
    maxAmount(Math.max(0, maxAmount - amount));
  }

  boolean consume(float amount) {
    if (amount >= 0 && amount <= currentAmount) {
      currentAmount -= amount;
      return true;
    }
    return false;
  }

  void restore(float amount) {
    currentAmount = Math.min(currentAmount + amount, maxAmount);
  }

  float restorePerSecond() {
    return restorePerSecond;
  }

  void restorePerSecond(float restorePerSecond) {
    this.restorePerSecond = restorePerSecond;
  }
}
