package rooms.soulweaver.level;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.level.DungeonLevel;
import engine.level.elements.tile.DoorTile;
import engine.level.utils.DesignLabel;
import engine.level.utils.LevelElement;
import engine.resources.Res;
import engine.utils.Point;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Tests for {@link SoulweaverPassageRevealShader} with an injected level handle. */
class SoulweaverPassageRevealShaderTest {

  private static final Point START = new Point(0, 0);
  private static final Point END = new Point(3, 1);
  private static final Point GATE = new Point(1, 0);

  private DungeonLevel level;
  private DoorTile door;

  /** Creates a small level with a door at the gate position. */
  @BeforeEach
  void setup() {
    level =
        new DungeonLevel(
            new LevelElement[][] {{LevelElement.FLOOR, LevelElement.DOOR, LevelElement.FLOOR}},
            DesignLabel.DEFAULT);
    door = (DoorTile) level.tileAt(GATE).orElseThrow();
  }

  /** Without a level the area stays hidden. */
  @Test
  void hidingWithoutLevel() {
    SoulweaverPassageRevealShader shader =
        new SoulweaverPassageRevealShader(START, END, GATE, Res.empty());

    assertTrue(shader.hiding());
  }

  /** While the gate is closed the area stays hidden. */
  @Test
  void hidingWhileGateClosed() {
    door.close();
    SoulweaverPassageRevealShader shader =
        new SoulweaverPassageRevealShader(START, END, GATE, Res.of(level));

    assertTrue(shader.hiding());
  }

  /** As soon as the gate is open the area is revealed. */
  @Test
  void notHidingWhenGateOpen() {
    door.open();
    SoulweaverPassageRevealShader shader =
        new SoulweaverPassageRevealShader(START, END, GATE, Res.of(level));

    assertFalse(shader.hiding());
  }
}
