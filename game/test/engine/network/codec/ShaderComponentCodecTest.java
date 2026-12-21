package engine.network.codec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import engine.network.messages.s2c.ShaderComponentState;
import engine.network.messages.s2c.ShaderComponentState.ShaderEntryState;
import engine.utils.components.draw.shader.AbstractShader;
import engine.utils.components.draw.shader.ColorGradeShader;
import engine.utils.components.draw.shader.EnergyFillShader;
import engine.utils.components.draw.shader.HueRemapShader;
import engine.utils.components.draw.shader.LevelHideShader;
import engine.utils.components.draw.shader.MagicBallShader;
import engine.utils.components.draw.shader.OutlineShader;
import engine.utils.components.draw.shader.PassthroughShader;
import engine.utils.components.draw.shader.ShineShader;
import engine.utils.components.draw.shader.SlotShader;
import engine.utils.components.draw.shader.WaterShader;
import feature.shader.ShaderComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import rooms.systemRecovery.util.shaders.SystemRecoveryAlarmShader;

/** Verifies that room-specific shaders used by multiplayer can cross the shared shader codec. */
class ShaderComponentCodecTest {

  @Test
  void systemRecoveryAlarmShaderCanBeEncodedAndRestored() {
    ShaderComponent source =
        new ShaderComponent("systemRecoveryAlarm", 0, new SystemRecoveryAlarmShader());

    ShaderComponentState state = ShaderComponentCodec.toState(source);
    assertEquals("system_recovery_alarm", state.shaders().getFirst().type());

    ShaderComponent restored = ShaderComponentCodec.fromState(state);
    assertInstanceOf(SystemRecoveryAlarmShader.class, restored.shaders().getFirst().shader());
    assertEquals("systemRecoveryAlarm", restored.shaders().getFirst().identifier());
  }

  @Test
  void everySupportedShaderSurvivesTheNetworkRoundTrip() {
    List<AbstractShader> shaders =
        List.of(
            new OutlineShader(),
            new ColorGradeShader(),
            new HueRemapShader(),
            new EnergyFillShader(),
            new ShineShader(),
            new PassthroughShader(),
            new LevelHideShader(),
            new SystemRecoveryAlarmShader(),
            new WaterShader().shoreField("images/shore.png"),
            new SlotShader(),
            new MagicBallShader());
    List<ShaderComponent.ShaderEntry> entries = new ArrayList<>();
    for (int i = 0; i < shaders.size(); i++) {
      // reversed order, so the codec has to keep the order and not the list position
      AbstractShader shader = shaders.get(i).enabled(false).upscaling(2);
      entries.add(new ShaderComponent.ShaderEntry("shader-" + i, shaders.size() - i, shader));
    }

    ShaderComponentState state = ShaderComponentCodec.toState(new ShaderComponent(entries));
    ShaderComponent restored =
        ShaderComponentCodec.fromState(
            ShaderComponentCodec.fromProto(ShaderComponentCodec.toProto(state)));

    assertEquals(state, ShaderComponentCodec.toState(restored));
  }

  @Test
  void unknownShaderTypeIsRejected() {
    ShaderComponentState state =
        new ShaderComponentState(
            List.of(new ShaderEntryState("glow", 0, "unknown", true, 1, Map.of())));

    assertThrows(IllegalArgumentException.class, () -> ShaderComponentCodec.fromState(state));
  }

  @Test
  void unsupportedShaderClassIsRejected() {
    ShaderComponent component = new ShaderComponent("custom", 0, mock(AbstractShader.class));

    assertThrows(IllegalArgumentException.class, () -> ShaderComponentCodec.toState(component));
  }

  @Test
  void missingComponentOrStateStaysNull() {
    assertNull(ShaderComponentCodec.toState((ShaderComponent) null));
    assertNull(ShaderComponentCodec.fromState((ShaderComponentState) null));
  }

  @Test
  void protoConversionNeedsAState() {
    assertThrows(IllegalArgumentException.class, () -> ShaderComponentCodec.toProto(null));
    assertThrows(IllegalArgumentException.class, () -> ShaderComponentCodec.fromProto(null));
  }
}
