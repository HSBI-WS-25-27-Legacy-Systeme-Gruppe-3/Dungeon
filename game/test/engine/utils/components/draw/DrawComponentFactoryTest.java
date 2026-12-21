package engine.utils.components.draw;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import engine.components.DrawComponent;
import engine.utils.components.draw.animation.Animation;
import engine.utils.components.draw.animation.AnimationConfig;
import engine.utils.components.draw.animation.SpritesheetConfig;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Tests for {@link DrawComponentFactory}. */
public class DrawComponentFactoryTest {

  private static final float DELTA = 1e-6f;
  private static final String TEXTURE_PATH = "animation/missing_texture.png";

  /** Verifies reconstruction with plain texture payloads. */
  @Test
  public void testFromDrawInfo_singleTexture() {
    DrawInfoData info =
        new DrawInfoData(
            TEXTURE_PATH,
            1.5f,
            2.0f,
            "idle",
            3,
            123,
            -0.25f,
            new DrawInfoData.AnimationConfigData(5, true, false, false),
            null,
            null);

    DrawComponent drawComponent = DrawComponentFactory.fromDrawInfo(info);
    Animation animation = drawComponent.currentAnimation();
    AnimationConfig animationConfig = animation.getConfig();

    assertFalse(animationConfig.config().isPresent());
    assertEquals(5, animationConfig.framesPerSprite());
    assertTrue(animationConfig.isLooping());
    assertFalse(animationConfig.centered());
    assertFalse(animationConfig.mirrored());
    assertEquals(1.5f, animation.getScaleX(), DELTA);
    assertEquals(2.0f, animation.getScaleY(), DELTA);
    assertEquals(15, animation.frameCount());
    assertEquals(123, drawComponent.depth());
    assertEquals(-0.25f, drawComponent.sortOffset(), DELTA);
  }

  /** Verifies reconstruction with explicit spritesheet payloads. */
  @Test
  public void testFromDrawInfo_spritesheet() {
    DrawInfoData info =
        new DrawInfoData(
            TEXTURE_PATH,
            null,
            null,
            "idle",
            1,
            -8,
            0f,
            new DrawInfoData.AnimationConfigData(2, false, true, true),
            new DrawInfoData.SpritesheetConfigData(8, 12, 1, 2, 3, 4),
            null);

    DrawComponent drawComponent = DrawComponentFactory.fromDrawInfo(info);
    Animation animation = drawComponent.currentAnimation();
    AnimationConfig animationConfig = animation.getConfig();
    SpritesheetConfig spritesheetConfig = animationConfig.config().orElseThrow();

    assertTrue(animationConfig.config().isPresent());
    assertEquals(8, spritesheetConfig.spriteWidth());
    assertEquals(12, spritesheetConfig.spriteHeight());
    assertEquals(1, spritesheetConfig.x());
    assertEquals(2, spritesheetConfig.y());
    assertEquals(3, spritesheetConfig.rows());
    assertEquals(4, spritesheetConfig.columns());
    assertEquals(2, animationConfig.framesPerSprite());
    assertFalse(animationConfig.isLooping());
    assertTrue(animationConfig.centered());
    assertTrue(animationConfig.mirrored());
    assertEquals(2, animation.frameCount());
    assertEquals(-8, drawComponent.depth());
  }

  /** Verifies frames-per-sprite values below 1 are clamped during reconstruction. */
  @Test
  public void testFromDrawInfo_framesPerSpriteGuard() {
    DrawInfoData info =
        new DrawInfoData(
            TEXTURE_PATH,
            null,
            null,
            "idle",
            4,
            77,
            0f,
            new DrawInfoData.AnimationConfigData(0, true, false, false),
            null,
            null);

    DrawComponent drawComponent = DrawComponentFactory.fromDrawInfo(info);
    Animation animation = drawComponent.currentAnimation();

    assertEquals(1, animation.getConfig().framesPerSprite());
    assertEquals(4, animation.frameCount());
    assertEquals(77, drawComponent.depth());
  }

  /** Verifies custom state definitions are reconstructed for spawn synchronization. */
  @Test
  public void testFromDrawInfo_customStateDefinitions() {
    DrawInfoData.StateAnimationData closedAnimation =
        new DrawInfoData.StateAnimationData(
            TEXTURE_PATH,
            null,
            null,
            new DrawInfoData.AnimationConfigData(1, true, false, false),
            null);
    DrawInfoData.StateAnimationData openAnimation =
        new DrawInfoData.StateAnimationData(
            TEXTURE_PATH,
            null,
            null,
            new DrawInfoData.AnimationConfigData(1, true, false, false),
            null);
    DrawInfoData info =
        new DrawInfoData(
            TEXTURE_PATH,
            null,
            null,
            "closed",
            0,
            2048,
            0f,
            new DrawInfoData.AnimationConfigData(1, true, false, false),
            null,
            List.of(
                new DrawInfoData.StateData(
                    "closed", DrawInfoData.StateType.BASIC, closedAnimation, null, null, null),
                new DrawInfoData.StateData(
                    "open", DrawInfoData.StateType.BASIC, openAnimation, null, null, null)));

    DrawComponent drawComponent = DrawComponentFactory.fromDrawInfo(info);

    assertTrue(drawComponent.hasState("closed"));
    assertTrue(drawComponent.hasState("open"));
    drawComponent.stateMachine().setState("open", null);
    assertEquals("open", drawComponent.currentStateName());
    assertEquals(2048, drawComponent.depth());
  }

  /** Verifies that a BASIC state uses its own animation settings and spritesheet geometry. */
  @Test
  public void testFromDrawInfo_customStatePreservesAnimationConfig() {
    DrawInfoData.StateAnimationData stateAnimation =
        new DrawInfoData.StateAnimationData(
            TEXTURE_PATH,
            1.5f,
            2.5f,
            new DrawInfoData.AnimationConfigData(7, false, true, true),
            new DrawInfoData.SpritesheetConfigData(8, 12, 1, 2, 3, 4));

    Animation animation =
        DrawComponentFactory.fromDrawInfo(withBasicState(stateAnimation)).currentAnimation();
    AnimationConfig config = animation.getConfig();
    SpritesheetConfig sheet = config.config().orElseThrow();

    assertEquals(7, config.framesPerSprite());
    assertFalse(config.isLooping());
    assertTrue(config.centered());
    assertTrue(config.mirrored());
    assertEquals(1.5f, config.scaleX(), DELTA);
    assertEquals(2.5f, config.scaleY(), DELTA);
    assertEquals(8, sheet.spriteWidth());
    assertEquals(12, sheet.spriteHeight());
    assertEquals(1, sheet.x());
    assertEquals(2, sheet.y());
    assertEquals(3, sheet.rows());
    assertEquals(4, sheet.columns());
  }

  /**
   * Verifies the lower bound for frames per sprite when reconstructing a state.
   *
   * @param framesPerSprite frame duration supplied by the state
   */
  @ParameterizedTest
  @ValueSource(ints = {-5, 0, 1})
  public void testFromDrawInfo_customStateClampsFramesPerSprite(int framesPerSprite) {
    DrawInfoData.StateAnimationData stateAnimation =
        new DrawInfoData.StateAnimationData(
            TEXTURE_PATH,
            null,
            null,
            new DrawInfoData.AnimationConfigData(framesPerSprite, true, false, false),
            null);

    Animation animation =
        DrawComponentFactory.fromDrawInfo(withBasicState(stateAnimation)).currentAnimation();

    assertEquals(1, animation.getConfig().framesPerSprite());
  }

  /**
   * Verifies stored and effective scales for both plain textures and BASIC states.
   *
   * @param scaleX optional horizontal scale
   * @param scaleY optional vertical scale
   * @param expectedX expected horizontal scale
   * @param storedY vertical scale stored in the configuration
   * @param effectiveY vertical scale used by the animation
   */
  @ParameterizedTest
  @CsvSource(
      nullValues = "null",
      value = {
        "null, null, 1.0, 0.0, 1.0",
        "2.5,  null, 2.5, 0.0, 2.5",
        "null, 3.0,  1.0, 3.0, 3.0",
        "2.0,  0.0,  2.0, 0.0, 2.0"
      })
  public void testFromDrawInfo_preservesOptionalScaling(
      Float scaleX, Float scaleY, float expectedX, float storedY, float effectiveY) {
    DrawInfoData.AnimationConfigData config =
        new DrawInfoData.AnimationConfigData(1, true, false, false);
    DrawInfoData plain =
        new DrawInfoData(TEXTURE_PATH, scaleX, scaleY, "idle", 0, 0, 0f, config, null, null);
    DrawInfoData state =
        withBasicState(
            new DrawInfoData.StateAnimationData(TEXTURE_PATH, scaleX, scaleY, config, null));

    for (DrawInfoData info : List.of(plain, state)) {
      Animation animation = DrawComponentFactory.fromDrawInfo(info).currentAnimation();
      String path = info == plain ? "plain texture" : "BASIC state";
      assertEquals(expectedX, animation.getScaleX(), DELTA, path);
      assertEquals(storedY, animation.getConfig().scaleY(), DELTA, path);
      assertEquals(effectiveY, animation.getScaleY(), DELTA, path);
    }
  }

  private static DrawInfoData withBasicState(DrawInfoData.StateAnimationData base) {
    DrawInfoData.StateData state =
        new DrawInfoData.StateData("idle", DrawInfoData.StateType.BASIC, base, null, null, null);
    // Distinct top-level values make accidental use of the outer configuration observable.
    return new DrawInfoData(
        TEXTURE_PATH,
        4f,
        5f,
        "idle",
        0,
        0,
        0f,
        new DrawInfoData.AnimationConfigData(9, true, false, false),
        null,
        List.of(state));
  }
}
