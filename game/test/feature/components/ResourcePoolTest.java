package feature.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests for {@link ResourcePool}. */
public class ResourcePoolTest {

  private static final float DELTA = 0.0001f;

  @Test
  void constructorClampsCurrentAmountToMaxAmount() {
    ResourcePool pool = new ResourcePool(100f, 150f, 5f);
    assertEquals(100f, pool.maxAmount(), DELTA);
    assertEquals(100f, pool.currentAmount(), DELTA);
    assertEquals(5f, pool.restorePerSecond(), DELTA);
  }

  @Test
  void maxAmountSetterClampsCurrentAmountOnlyWhenAboveMax() {
    ResourcePool pool = new ResourcePool(100f, 80f, 5f);

    pool.maxAmount(120f);
    assertEquals(120f, pool.maxAmount(), DELTA);
    assertEquals(80f, pool.currentAmount(), DELTA);

    pool.maxAmount(50f);
    assertEquals(50f, pool.maxAmount(), DELTA);
    assertEquals(50f, pool.currentAmount(), DELTA);
  }

  @Test
  void currentAmountSetterClampsToMaxAmount() {
    ResourcePool pool = new ResourcePool(100f, 50f, 5f);

    pool.currentAmount(75f);
    assertEquals(75f, pool.currentAmount(), DELTA);

    pool.currentAmount(150f);
    assertEquals(100f, pool.currentAmount(), DELTA);
  }

  @Test
  void increaseAndDecreaseMaxAmountUpdateBounds() {
    ResourcePool pool = new ResourcePool(100f, 90f, 5f);

    pool.increaseMaxAmount(25f);
    assertEquals(125f, pool.maxAmount(), DELTA);
    assertEquals(90f, pool.currentAmount(), DELTA);

    pool.decreaseMaxAmount(50f);
    assertEquals(75f, pool.maxAmount(), DELTA);
    assertEquals(75f, pool.currentAmount(), DELTA);

    pool.decreaseMaxAmount(200f);
    assertEquals(0f, pool.maxAmount(), DELTA);
    assertEquals(0f, pool.currentAmount(), DELTA);
  }

  @Test
  void consumeSucceedsOnlyForNonNegativeAmountsWithinCurrentAmount() {
    ResourcePool pool = new ResourcePool(100f, 40f, 5f);

    assertTrue(pool.consume(15f));
    assertEquals(25f, pool.currentAmount(), DELTA);

    assertFalse(pool.consume(30f));
    assertEquals(25f, pool.currentAmount(), DELTA);

    assertFalse(pool.consume(-5f));
    assertEquals(25f, pool.currentAmount(), DELTA);
  }

  @Test
  void restoreClampsToMaxAmount() {
    ResourcePool pool = new ResourcePool(100f, 80f, 5f);

    pool.restore(10f);
    assertEquals(90f, pool.currentAmount(), DELTA);

    pool.restore(50f);
    assertEquals(100f, pool.currentAmount(), DELTA);
  }

  @Test
  void restorePerSecondGetterAndSetter() {
    ResourcePool pool = new ResourcePool(100f, 50f, 2f);
    pool.restorePerSecond(7.5f);
    assertEquals(7.5f, pool.restorePerSecond(), DELTA);
  }
}
