package rooms.soulweaver.level;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.math.Vector3;
import engine.level.elements.ILevel;
import engine.resources.Res;
import engine.utils.Point;
import engine.utils.components.draw.shader.AbstractShader;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** Tests for {@link SoulweaverSteamShader} with an injected level handle. */
class SoulweaverSteamShaderTest {

  /** Without a level there are no steam sources. */
  @Test
  void noSteamSourcesWithoutLevel() {
    SoulweaverSteamShader shader = new SoulweaverSteamShader(Res.empty());

    assertTrue(steamSources(shader).isEmpty());
  }

  /** The steam sources are taken from the named points of the given level. */
  @Test
  void steamSourcesFromNamedPointsOfLevel() {
    ILevel level = Mockito.mock(ILevel.class);
    Mockito.when(level.namedPoints())
        .thenReturn(
            Map.of(
                "maze-origin", new Point(10, 10),
                "loop-departure", new Point(5, 5)));
    SoulweaverSteamShader shader = new SoulweaverSteamShader(Res.of(level));

    List<Vector3> sources = steamSources(shader);

    // three pipe outlets of the maze plus the sluice
    assertEquals(4, sources.size());
    assertEquals(new Vector3(4, 5, 1.6f), sources.get(3));
  }

  private static List<Vector3> steamSources(SoulweaverSteamShader shader) {
    AbstractShader.UniformBinding binding = shader.getUniforms(1).get(0);
    return ((AbstractShader.Vector3ArrayUniform) binding).values();
  }
}
