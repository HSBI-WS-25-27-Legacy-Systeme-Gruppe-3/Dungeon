package feature.skills.self;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;

import com.badlogic.gdx.utils.TimeUtils;
import engine.Entity;
import engine.Game;
import engine.components.DrawComponent;
import engine.components.PositionComponent;
import engine.utils.Direction;
import engine.utils.Point;
import feature.components.AttachmentComponent;
import feature.components.CollideComponent;
import feature.components.HealthComponent;
import feature.systems.AttachmentSystem;
import feature.systems.EventScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import testingUtils.CleanGame;

@CleanGame
class MeleeAttackSkillCharacterizationTest {

  @BeforeEach
  void clearScheduledActionsBeforeTest() {
    EventScheduler.clear();
  }

  @AfterEach
  void clearScheduledActionsAfterTest() {
    EventScheduler.clear();
  }

  @ParameterizedTest
  @CsvSource({
    "UP, 2, 4, 90",
    "RIGHT, 3, 3, 0",
    "DOWN, 2, 2, 270",
    "LEFT, 1, 3, 180",
    "NONE, 2, 3, 45"
  })
  void createsAttackAtExpectedPositionAndRotation(
      Direction direction, float expectedX, float expectedY, float expectedRotation) {
    Entity caster = createCaster(direction);
    try (var game = mockStatic(Game.class)) {
      Entity attack = createAttack(caster, game);
      PositionComponent position = attack.fetch(PositionComponent.class).orElseThrow();
      AttachmentComponent attachment = attack.fetch(AttachmentComponent.class).orElseThrow();

      assertEquals(new Point(expectedX, expectedY), position.position());
      assertEquals(expectedRotation, position.rotation());
      assertTrue(attack.fetch(DrawComponent.class).isPresent());
      assertFalse(attack.fetch(CollideComponent.class).orElseThrow().isSolid());
      assertTrue(attachment.isRotatingWithOrigin());
      assertTrue(attachment.isTextureRotating());
      assertEquals(0.75f, attachment.getScale());
    }
  }

  @Test
  void createsNoAttackWithoutPositionComponent() {
    Entity caster = new Entity();
    try (var game = mockStatic(Game.class);
        var scheduler = mockStatic(EventScheduler.class);
        var draw = mockConstruction(DrawComponent.class)) {
      assertTrue(new MeleeAttackSkill(5).execute(caster));

      game.verifyNoInteractions();
      scheduler.verifyNoInteractions();
      assertTrue(draw.constructed().isEmpty());
    }
  }

  @Test
  void ignoresCollisionWithEntityWithoutHealthComponent() {
    Entity caster = createCaster(Direction.RIGHT);
    Entity target = new Entity();
    try (var game = mockStatic(Game.class)) {
      Entity attack = createAttack(caster, game);
      CollideComponent collision = attack.fetch(CollideComponent.class).orElseThrow();

      assertDoesNotThrow(() -> collision.onEnter(attack, target, Direction.RIGHT));
      assertTrue(target.fetch(HealthComponent.class).isEmpty());
      game.verify(() -> Game.remove(attack), never());
    }
  }

  @Test
  void removesAttackAfter230Milliseconds() {
    Entity caster = createCaster(Direction.RIGHT);
    EventScheduler scheduler = new EventScheduler();
    try (var game = mockStatic(Game.class);
        var clock = mockStatic(TimeUtils.class)) {
      clock.when(TimeUtils::millis).thenReturn(1000L);
      Entity attack = createAttack(caster, game);

      clock.when(TimeUtils::millis).thenReturn(1229L);
      scheduler.execute();
      game.verify(() -> Game.remove(attack), never());

      clock.when(TimeUtils::millis).thenReturn(1230L);
      scheduler.execute();
      game.verify(() -> Game.remove(attack));

      clock.when(TimeUtils::millis).thenReturn(1231L);
      scheduler.execute();
      game.verify(() -> Game.remove(attack));
    }
  }

  private Entity createCaster(Direction direction) {
    Entity caster = new Entity();
    PositionComponent position = new PositionComponent(2f, 3f, direction);
    position.rotation(45f);
    caster.add(position);
    return caster;
  }

  private Entity createAttack(Entity caster, MockedStatic<Game> game) {
    try (var draw = mockConstruction(DrawComponent.class);
        var attachments = mockStatic(AttachmentSystem.class)) {
      assertTrue(new MeleeAttackSkill(5).execute(caster));
      ArgumentCaptor<Entity> attack = ArgumentCaptor.forClass(Entity.class);
      game.verify(() -> Game.add(attack.capture()));
      return attack.getValue();
    }
  }
}
