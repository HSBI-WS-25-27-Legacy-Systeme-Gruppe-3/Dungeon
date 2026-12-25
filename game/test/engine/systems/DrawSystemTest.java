package engine.systems;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Affine2;
import com.badlogic.gdx.math.Vector2;
import engine.Component;
import engine.Entity;
import engine.Game;
import engine.components.DrawComponent;
import engine.components.PositionComponent;
import engine.input.CursorUtils;
import engine.level.Tile;
import engine.level.elements.ILevel;
import engine.rendering.AtmosphereRenderer;
import engine.resources.Resources;
import engine.utils.Point;
import engine.utils.Rectangle;
import engine.utils.components.draw.DepthLayer;
import engine.utils.components.draw.DrawConfig;
import engine.utils.components.draw.FrameBufferPool;
import engine.utils.components.draw.shader.AbstractShader;
import engine.utils.components.draw.shader.ShaderList;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import testingUtils.CleanGame;

@CleanGame
class DrawSystemTest {

  private final Map<Field, Object> previousStatics = new LinkedHashMap<>();
  private final Graphics graphics = mock(Graphics.class);
  private final FrameBufferPool pool = mock(FrameBufferPool.class);
  private final SpriteBatch batch = mock(SpriteBatch.class);
  private final SpriteBatch shaderBatch = mock(SpriteBatch.class);
  private final ShaderProgram shaderProgram = mock(ShaderProgram.class);
  private final List<FrameBuffer> acquiredBuffers = new ArrayList<>();
  private DrawSystem system;
  private AtmosphereRenderer atmosphere;

  @BeforeEach
  void setUp() throws ReflectiveOperationException {
    Gdx.gl = mock(GL20.class);
    Gdx.graphics = graphics;
    resize(640, 480);

    replaceStatic("INSTANCE", null);
    replaceStatic("BATCH", batch);
    replaceStatic("FBO_BATCH", shaderBatch);
    try (var pools = mockStatic(FrameBufferPool.class);
        var atmospheres = mockConstruction(AtmosphereRenderer.class)) {
      pools.when(FrameBufferPool::getInstance).thenReturn(pool);
      system = DrawSystem.getInstance();
      atmosphere = atmospheres.constructed().getFirst();
    }

    when(pool.obtain(anyInt(), anyInt()))
        .thenAnswer(
            invocation -> {
              FrameBuffer buffer = mock(FrameBuffer.class);
              Texture texture = mock(Texture.class);
              when(texture.getWidth()).thenReturn(invocation.getArgument(0));
              when(texture.getHeight()).thenReturn(invocation.getArgument(1));
              when(buffer.getColorBufferTexture()).thenReturn(texture);
              acquiredBuffers.add(buffer);
              return buffer;
            });
    when(atmosphere.width()).thenReturn(640);
    when(atmosphere.height()).thenReturn(480);
    when(atmosphere.grade(any(), any(), any(), eq(batch)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @AfterEach
  void restoreDrawSystemStatics() throws IllegalAccessException {
    for (var entry : previousStatics.entrySet()) {
      entry.getKey().set(null, entry.getValue());
    }
  }

  @Test
  void skipsRenderingBeforeTheWindowSizeIsKnown() {
    system.render(0.25f);

    verifyNoInteractions(atmosphere, pool, batch);
  }

  @Test
  void presentsTheGradedSceneAndReturnsEveryTemporaryBuffer() {
    system.execute();
    system.render(0.25f);

    FrameBuffer scene = acquiredBuffers.getFirst();
    InOrder frame = inOrder(atmosphere, pool);
    frame.verify(atmosphere).beginFrame(null, 640, 480, 0.25f, 0f);
    frame.verify(atmosphere).drawFloor(batch);
    frame.verify(atmosphere).drawWalls(batch, 0f);
    frame.verify(atmosphere).grade(eq(scene), any(), any(), eq(batch));
    frame.verify(atmosphere).present(scene, batch);
    frame.verify(atmosphere).endFrame();
    frame.verify(pool).update();
    acquiredBuffers.forEach(buffer -> verify(pool).free(buffer));
    assertEquals(0.25f, DrawSystem.secondsElapsed());
  }

  @Test
  void endsTheAtmosphereFrameWhenRenderingThrows() {
    system.execute();
    var failure = new IllegalStateException("Frame unavailable");
    doThrow(failure).when(pool).obtain(640, 480);

    assertSame(failure, assertThrows(IllegalStateException.class, () -> system.render(0.25f)));

    verify(atmosphere).endFrame();
    verify(atmosphere, never()).present(any(), any());
  }

  @Test
  void resizeDebouncesInteractiveChangesAndIgnoresMinimizedWindow() {
    system.useCurrentWindowSizeImmediately();
    resize(800, 600);
    system.execute();

    system.render(0.1f);

    verify(atmosphere).beginFrame(null, 640, 480, 0.1f, 0f);
    for (int i = 0; i < 6; i++) {
      system.execute();
    }
    system.render(0.1f);
    verify(atmosphere).beginFrame(null, 800, 600, 0.1f, 0.1f);

    resize(1024, 768);
    system.useCurrentWindowSizeImmediately();
    resize(0, 0);
    system.execute();
    system.useCurrentWindowSizeImmediately();

    system.render(0.1f);

    verify(atmosphere).beginFrame(null, 1024, 768, 0.1f, 0.2f);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 1, 2})
  void shaderPassesReturnTheLastTargetAndFreeTheOtherBuffer(int passes) {
    TextureRegion sprite = mock(TextureRegion.class);
    when(sprite.getRegionWidth()).thenReturn(10);
    when(sprite.getRegionHeight()).thenReturn(6);
    when(shaderBatch.getShader()).thenReturn(shaderProgram);

    ShaderList shaders = new ShaderList();
    AbstractShader outside = shader(0, 1);
    when(outside.worldBounds()).thenReturn(new Rectangle(1, 1, 100, 100));
    shaders.add("outside", outside);
    List<AbstractShader> visible = new ArrayList<>();
    for (int i = 0; i < passes; i++) {
      AbstractShader pass = shader(2, 2);
      visible.add(pass);
      shaders.add("visible-" + i, pass, -i);
    }

    FrameBuffer result;
    try (var cursor = mockStatic(CursorUtils.class)) {
      cursor.when(CursorUtils::positionInWorld).thenReturn(new Point(0, 0));
      result = system.processShaders(sprite, shaders);
    }

    int upscale = passes == 0 ? 1 : 2;
    int padding = passes * 2;
    verify(pool, times(2)).obtain((10 + 2 * padding) * upscale, (6 + 2 * padding) * upscale);
    verify(shaderBatch)
        .draw(sprite, padding * upscale, padding * upscale, 10 * upscale, 6 * upscale);
    verify(outside, never()).bind(any(SpriteBatch.class), anyInt());
    if (!visible.isEmpty()) {
      InOrder shaderOrder = inOrder(visible.toArray());
      for (AbstractShader pass : visible.reversed()) {
        shaderOrder.verify(pass).bind(shaderBatch, upscale);
        shaderOrder.verify(pass).unbind(shaderBatch);
      }
    }
    assertSame(acquiredBuffers.get(passes % 2), result);
    verify(pool).free(acquiredBuffers.get(1 - passes % 2));
    verify(pool, never()).free(result);
    assertEquals(passes, DrawSystem.shadersActiveLastFrame());
  }

  @Test
  void drawsMirroredSpriteWithinTheSameBoundsWithPremultipliedTint() {
    Sprite sprite = mock(Sprite.class);
    DrawConfig config = new DrawConfig().withMirrored(true).withTintColor(0xff000080);

    system.draw(new Point(3, 5), sprite, config);

    float alpha = 128f / 255f;
    verify(batch).setColor(new Color(alpha, 0, 0, alpha));
    verify(batch).setBlendFunction(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
    ArgumentCaptor<Affine2> transform = ArgumentCaptor.forClass(Affine2.class);
    verify(batch).draw(eq(sprite), eq(1f), eq(1f), transform.capture());
    Vector2 left = new Vector2(0, 0);
    Vector2 right = new Vector2(1, 0);
    transform.getValue().applyTo(left);
    transform.getValue().applyTo(right);
    assertEquals(new Vector2(4, 5), left);
    assertEquals(new Vector2(3, 5), right);
  }

  @Test
  void rendersAnEntityUntilItIsRemoved() {
    Entity entity = addEntity(drawComponent(DepthLayer.Normal));
    assertRendered(1, entity);

    Game.remove(entity);

    assertRendered(0, entity);
  }

  @Test
  void replacingTheDrawComponentMovesTheEntityToTheNewDepth() {
    Entity entity = addEntity(drawComponent(DepthLayer.Player));

    entity.add(drawComponent(DepthLayer.Normal));

    assertRendered(1, entity);
  }

  @Test
  void forgetsARemovedEntityWhoseDrawComponentWasReplaced() {
    Entity entity = addEntity(drawComponent(DepthLayer.Player));
    entity.add(drawComponent(DepthLayer.Normal));

    Game.remove(entity);

    assertRendered(0, entity);
  }

  @ParameterizedTest
  @ValueSource(classes = {DrawComponent.class, PositionComponent.class})
  void forgetsAnEntityThatLosesARequiredComponent(Class<? extends Component> required) {
    Entity entity = addEntity(drawComponent(DepthLayer.Normal));

    entity.remove(required);

    assertRendered(0, entity);
  }

  @Test
  void forgetsARemovedEntityWhoseDepthWasSetOnTheComponent() {
    DrawComponent draw = drawComponent(DepthLayer.Normal);
    Entity entity = addEntity(draw);
    draw.depth(DepthLayer.Player.depth());

    Game.remove(entity);

    assertRendered(0, entity);
  }

  @Test
  void removalCanBeTriggeredAgainAfterADepthChange() {
    // SoulweaverRiderSystem does this for a rider that has already left the game.
    Entity entity = addEntity(drawComponent(DepthLayer.Normal));
    Game.remove(entity);
    system.changeEntityDepth(entity, DepthLayer.Player.depth());

    system.triggerOnRemove(entity);

    assertRendered(0, entity);
  }

  @Test
  void returnsTheCachedBufferOfAnEntityThatLosesItsDrawComponent() {
    // A visible tile keeps the entity on screen, wherever the camera is.
    Tile tile = mock(Tile.class);
    when(tile.visible()).thenReturn(true);
    ILevel level = mock(ILevel.class);
    when(level.tileAt(any(Point.class))).thenReturn(Optional.of(tile));
    Resources.insert(ILevel.class, level);
    Sprite sprite = mock(Sprite.class);
    ShaderList shaders = new ShaderList();
    shaders.add("glow", shader(0, 1));
    DrawComponent draw = drawComponent(DepthLayer.Normal);
    draw.setVisible(true);
    doReturn(sprite).when(draw).getSprite();
    doReturn(shaders).when(draw).shaders();
    doReturn(1f).when(draw).getWidth();
    doReturn(1f).when(draw).getHeight();
    when(shaderBatch.getShader()).thenReturn(shaderProgram);
    Entity entity = addEntity(draw);
    // The frame ends after the entity's shaders ran, but before their result is drawn.
    doThrow(new IllegalStateException("Frame aborted")).when(atmosphere).hide(any());
    system.useCurrentWindowSizeImmediately();
    try (var cursor = mockStatic(CursorUtils.class)) {
      cursor.when(CursorUtils::positionInWorld).thenReturn(new Point(0, 0));
      assertThrows(IllegalStateException.class, () -> system.render(0.1f));
    }
    FrameBuffer cached = acquiredBuffers.getLast();
    verify(pool, never()).free(cached);

    entity.remove(DrawComponent.class);

    verify(pool).free(cached);
  }

  private Entity addEntity(DrawComponent draw) {
    Game.add(system);
    Entity entity = Entity.createLocalEntity();
    entity.add(new PositionComponent(0, 0));
    entity.add(draw);
    Game.add(entity);
    return entity;
  }

  private static DrawComponent drawComponent(DepthLayer layer) {
    // Real methods without the constructor, which needs textures; the component is invisible.
    DrawComponent draw = mock(DrawComponent.class, CALLS_REAL_METHODS);
    draw.depth(layer.depth());
    return draw;
  }

  private void assertRendered(int times, Entity entity) {
    system.useCurrentWindowSizeImmediately();
    clearInvocations(atmosphere);
    system.render(0.1f);
    verify(atmosphere, times(times)).addEntity(eq(entity), any(), any(), anyBoolean());
  }

  private void resize(int width, int height) {
    when(graphics.getWidth()).thenReturn(width);
    when(graphics.getHeight()).thenReturn(height);
  }

  private void replaceStatic(String name, Object replacement) throws ReflectiveOperationException {
    Field field = DrawSystem.class.getDeclaredField(name);
    field.setAccessible(true);
    previousStatics.put(field, field.get(null));
    field.set(null, replacement);
  }

  private static AbstractShader shader(int padding, int upscaling) {
    AbstractShader shader = mock(AbstractShader.class);
    when(shader.enabled()).thenReturn(true);
    when(shader.padding()).thenReturn(padding);
    when(shader.upscaling()).thenReturn(upscaling);
    return shader;
  }
}
