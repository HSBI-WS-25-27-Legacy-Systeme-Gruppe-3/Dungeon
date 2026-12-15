package feature.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StaminaComponentTest {

  @Test
  void rejectsNegativeAmount() {
    StaminaComponent stamina = new StaminaComponent(100, 95, 0);

    assertFalse(stamina.consume(-10));
    assertEquals(95f, stamina.currentAmount());
  }

  @Test
  void acceptsZeroAmount() {
    StaminaComponent stamina = new StaminaComponent(100, 95, 0);

    assertTrue(stamina.consume(0));
    assertEquals(95f, stamina.currentAmount());
  }

  @Test
  void consumesPositiveAmount() {
    StaminaComponent stamina = new StaminaComponent(100, 95, 0);

    assertTrue(stamina.consume(10));
    assertEquals(85f, stamina.currentAmount());
  }

  @Test
  void rejectsInsufficientAmount() {
    StaminaComponent stamina = new StaminaComponent(100, 95, 0);

    assertFalse(stamina.consume(100));
    assertEquals(95f, stamina.currentAmount());
  }

  @Test
  void consumesEntireAmount() {
    StaminaComponent stamina = new StaminaComponent(100, 95, 0);

    assertTrue(stamina.consume(95));
    assertEquals(0f, stamina.currentAmount());
  }
}
