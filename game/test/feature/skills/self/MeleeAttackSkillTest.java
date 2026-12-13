package feature.skills.self;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;

import engine.Entity;
import engine.Game;
import engine.components.CollideComponent;
import engine.components.DrawComponent;
import engine.components.PlayerComponent;
import engine.components.PositionComponent;
import engine.utils.Direction;
import feature.ai.transition.ProtectOnAttack;
import feature.components.HealthComponent;
import feature.health.Damage;
import feature.health.DamageType;
import feature.systems.AttachmentSystem;
import feature.systems.EventScheduler;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import testingUtils.CleanGame;

@CleanGame
class MeleeAttackSkillTest {

  private static final int DAMAGE = 5;

  @Test
  void recordsCasterAsDamageSource() {
    Entity caster = createCaster();
    Entity target = new Entity();
    HealthComponent health = new HealthComponent(20);
    target.add(health);

    AtomicReference<Entity> callbackSource = new AtomicReference<>();
    health.onHit((source, damage) -> callbackSource.set(source));

    Entity attack = createAttack(caster);
    collide(attack, target);

    assertSame(caster, health.lastDamageCause().orElseThrow());
    assertSame(caster, callbackSource.get());
  }

  @Test
  void triggersProtectOnAttackForPlayerMeleeHit() {
    Entity caster = createCaster();
    Entity target = new Entity();
    target.add(new HealthComponent(20));

    Entity protector = new Entity();
    ProtectOnAttack transition = new ProtectOnAttack(target);

    assertFalse(transition.apply(protector));

    Entity attack = createAttack(caster);
    collide(attack, target);

    assertTrue(transition.apply(protector));
  }

  @Test
  void doesNotDamageCaster() {
    Entity caster = createCaster();
    HealthComponent health = new HealthComponent(20);
    caster.add(health);

    Entity attack = createAttack(caster);
    collide(attack, caster);

    assertEquals(0, health.calculateDamageOf(DamageType.PHYSICAL));
    assertTrue(health.lastDamageCause().isEmpty());
  }

  @Test
  void preservesDamageAmountAndType() {
    Entity caster = createCaster();
    Entity target = new Entity();
    HealthComponent health = new HealthComponent(20);
    target.add(health);

    AtomicReference<Damage> receivedDamage = new AtomicReference<>();
    health.onHit((source, damage) -> receivedDamage.set(damage));

    Entity attack = createAttack(caster);
    collide(attack, target);

    Damage damage = receivedDamage.get();
    assertNotNull(damage);
    assertEquals(DAMAGE, damage.damageAmount());
    assertEquals(DamageType.PHYSICAL, damage.damageType());
    assertEquals(DAMAGE, health.calculateDamageOf(DamageType.PHYSICAL));
  }

  private Entity createCaster() {
    Entity caster = new Entity();
    caster.add(new PlayerComponent());
    caster.add(new PositionComponent(2f, 2f, Direction.RIGHT));
    return caster;
  }

  private Entity createAttack(Entity caster) {
    try (var game = mockStatic(Game.class);
        var draw = mockConstruction(DrawComponent.class);
        var scheduler = mockStatic(EventScheduler.class);
        var attachments = mockStatic(AttachmentSystem.class)) {

      MeleeAttackSkill skill = new MeleeAttackSkill(DAMAGE);
      assertTrue(skill.execute(caster));

      ArgumentCaptor<Entity> captor = ArgumentCaptor.forClass(Entity.class);
      game.verify(() -> Game.add(captor.capture()));

      return captor.getValue();
    }
  }

  private void collide(Entity attack, Entity target) {
    attack.fetch(CollideComponent.class).orElseThrow().onEnter(attack, target, Direction.RIGHT);
  }
}
