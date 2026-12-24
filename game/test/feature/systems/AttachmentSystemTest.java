package feature.systems;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;

import engine.Entity;
import engine.Game;
import engine.components.DrawComponent;
import engine.components.PositionComponent;
import engine.network.handler.INetworkHandler;
import engine.utils.Direction;
import engine.utils.Point;
import engine.utils.Vector2;
import feature.components.AttachmentComponent;
import feature.skills.self.MeleeAttackSkill;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import testingUtils.CleanGame;
import testingUtils.MockNetworkHandler;

/**
 * Characterization tests for the {@link AttachmentSystem}.
 *
 * <p>The origin stands at (3, 4), every copy starts at (0, 0).
 */
@CleanGame
class AttachmentSystemTest {

  private final AttachmentSystem system = new AttachmentSystem();
  private final PositionComponent origin = new PositionComponent(3, 4);
  private final PositionComponent copy = new PositionComponent(0, 0);
  private INetworkHandler previousNetworkHandler;

  @BeforeEach
  void setUp() {
    previousNetworkHandler = MockNetworkHandler.current();
    Game.add(system);
  }

  @AfterEach
  void tearDown() {
    // A melee attack schedules its own removal.
    EventScheduler.clear();
    MockNetworkHandler.useNetworkHandler(previousNetworkHandler);
  }

  /**
   * Without an offset, the copy stands in front of the origin and turns with it.
   *
   * @param view view direction of the origin
   * @param x expected horizontal position of the copy
   * @param y expected vertical position of the copy
   * @param rotation expected rotation of the copy
   */
  @ParameterizedTest
  @CsvSource({"UP, 3, 6, 90", "RIGHT, 5, 4, 0", "DOWN, 3, 2, 270", "LEFT, 1, 4, 180"})
  void zeroOffsetPlacesCopyInFrontOfOrigin(Direction view, float x, float y, float rotation) {
    AttachmentComponent attachment = new AttachmentComponent(Vector2.ZERO, copy, origin, true);
    attachment.setScale(2);
    addEntity(copy, attachment);
    origin.viewDirection(view);

    system.execute();

    assertEquals(new Point(x, y), copy.position());
    assertEquals(rotation, copy.rotation());
  }

  /** With an offset, the copy follows at a fixed distance and ignores the view direction. */
  @Test
  void fixedOffsetIsKeptWhenOriginMovesAndTurns() {
    AttachmentComponent attachment = new AttachmentComponent(Vector2.of(1, -1), copy, origin);
    attachment.setScale(2);
    addEntity(copy, attachment);

    system.execute();
    assertEquals(new Point(5, 2), copy.position());

    origin.position(new Point(10, 10));
    origin.viewDirection(Direction.UP);
    system.execute();
    assertEquals(new Point(12, 8), copy.position());
    assertEquals(0, copy.rotation());
  }

  /** Several copies can follow the same origin. */
  @Test
  void twoCopiesFollowTheSameOrigin() {
    PositionComponent secondCopy = new PositionComponent(0, 0);
    addEntity(copy, new AttachmentComponent(Vector2.of(1, 0), copy, origin));
    addEntity(secondCopy, new AttachmentComponent(Vector2.of(0, 1), secondCopy, origin));

    system.execute();

    assertEquals(new Point(4, 4), copy.position());
    assertEquals(new Point(3, 5), secondCopy.position());
  }

  /** The attack of the {@link MeleeAttackSkill} follows its caster. */
  @Test
  void meleeAttackFollowsItsCaster() {
    // The spawn message of the attack would need real draw data.
    MockNetworkHandler.useNetworkHandler(mock(INetworkHandler.class));
    Entity caster = new Entity();
    caster.add(origin);
    try (var draw = mockConstruction(DrawComponent.class)) {
      assertTrue(new MeleeAttackSkill(5).execute(caster));
    }
    Entity attack = Game.levelEntities(Set.of(AttachmentComponent.class)).findFirst().orElseThrow();

    origin.position(new Point(10, 10));
    origin.viewDirection(Direction.RIGHT);
    system.execute();

    PositionComponent attackPosition = attack.fetch(PositionComponent.class).orElseThrow();
    assertEquals(new Point(10.75f, 10), attackPosition.position());
    assertEquals(0, attackPosition.rotation());
  }

  /** Removing an origin without an own attachment does not detach its copy. */
  @Test
  void copyStaysAttachedWhenOriginIsRemoved() {
    Entity originEntity = new Entity();
    originEntity.add(origin);
    Game.add(originEntity);
    addEntity(copy, new AttachmentComponent(Vector2.of(1, 0), copy, origin));

    Game.remove(originEntity);
    system.execute();

    assertEquals(new Point(4, 4), copy.position());
  }

  /** Removing an origin that is attached itself breaks the next update. */
  @Test
  void executeFailsWhenAttachedOriginIsRemoved() {
    PositionComponent lastCopy = new PositionComponent(0, 0);
    Entity middle = addEntity(copy, new AttachmentComponent(Vector2.of(1, 0), copy, origin));
    addEntity(lastCopy, new AttachmentComponent(Vector2.of(1, 0), lastCopy, copy));

    Game.remove(middle);

    assertThrows(NullPointerException.class, system::execute);
  }

  /** Removing a copy and adding it again breaks the next update. */
  @Test
  void executeFailsWhenCopyIsAddedAgain() {
    Entity entity = addEntity(copy, new AttachmentComponent(Vector2.of(1, 0), copy, origin));

    Game.remove(entity);
    Game.add(entity);

    assertThrows(NullPointerException.class, system::execute);
  }

  /** Without a registered system, the static map keeps the entries of removed entities. */
  @Test
  void attachmentOfRemovedEntityStaysInStaticMapWithoutSystem()
      throws ReflectiveOperationException {
    Game.remove(AttachmentSystem.class);
    Entity entity = addEntity(copy, new AttachmentComponent(Vector2.of(1, 0), copy, origin));

    Game.remove(entity);

    Field attachmentMap = AttachmentSystem.class.getDeclaredField("attachmentMap");
    attachmentMap.setAccessible(true);
    assertTrue(((Map<?, ?>) attachmentMap.get(null)).containsKey(copy));
    AttachmentSystem.unregisterAttachment(copy);
  }

  private static Entity addEntity(PositionComponent position, AttachmentComponent attachment) {
    Entity entity = new Entity();
    entity.add(position);
    entity.add(attachment);
    Game.add(entity);
    return entity;
  }
}
