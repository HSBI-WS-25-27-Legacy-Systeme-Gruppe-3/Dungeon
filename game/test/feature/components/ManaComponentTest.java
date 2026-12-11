package feature.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ManaComponentTest {

  @Test
  void rejectsNegativeAmount() {
    ManaComponent mana = new ManaComponent(100, 95, 0);

    assertFalse(mana.consume(-10));
    assertEquals(95f, mana.currentAmount());
  }

  @Test
  void acceptsZeroAmount() {
    ManaComponent mana = new ManaComponent(100, 95, 0);

    assertTrue(mana.consume(0));
    assertEquals(95f, mana.currentAmount());
  }

  @Test
  void consumesPositiveAmount() {
    ManaComponent mana = new ManaComponent(100, 95, 0);

    assertTrue(mana.consume(10));
    assertEquals(85f, mana.currentAmount());
  }

  @Test
  void rejectsInsufficientAmount() {
    ManaComponent mana = new ManaComponent(100, 95, 0);

    assertFalse(mana.consume(100));
    assertEquals(95f, mana.currentAmount());
  }

  @Test
  void consumesEntireAmount() {
    ManaComponent mana = new ManaComponent(100, 95, 0);

    assertTrue(mana.consume(95));
    assertEquals(0f, mana.currentAmount());
  }
}
