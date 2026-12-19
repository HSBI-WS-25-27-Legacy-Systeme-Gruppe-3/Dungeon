package testingUtils;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Audio;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Net;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.GL31;
import com.badlogic.gdx.graphics.GL32;

/**
 * Saves the static fields of {@link Gdx} before each test and restores them after it.
 *
 * <p>Tests often replace {@code Gdx.input}, {@code Gdx.graphics} or {@code Gdx.gl} with mocks or
 * set them to {@code null}. Without a restore, later tests see these values instead of the headless
 * environment from {@link LibgdxTestStartupListener} and depend on the test order. Tests with
 * {@link CleanGame} can therefore change these fields without restoring them.
 */
public final class GdxStateReset implements TestStateReset {

  private Application app;
  private Graphics graphics;
  private Audio audio;
  private Input input;
  private Files files;
  private Net net;
  private GL20 gl;
  private GL20 gl20;
  private GL30 gl30;
  private GL31 gl31;
  private GL32 gl32;

  /** Saves the current values. The fields themselves stay unchanged. */
  @Override
  public void before() {
    app = Gdx.app;
    graphics = Gdx.graphics;
    audio = Gdx.audio;
    input = Gdx.input;
    files = Gdx.files;
    net = Gdx.net;
    gl = Gdx.gl;
    gl20 = Gdx.gl20;
    gl30 = Gdx.gl30;
    gl31 = Gdx.gl31;
    gl32 = Gdx.gl32;
  }

  /** Restores the values saved in {@link #before()}. */
  @Override
  public void after() {
    Gdx.app = app;
    Gdx.graphics = graphics;
    Gdx.audio = audio;
    Gdx.input = input;
    Gdx.files = files;
    Gdx.net = net;
    Gdx.gl = gl;
    Gdx.gl20 = gl20;
    Gdx.gl30 = gl30;
    Gdx.gl31 = gl31;
    Gdx.gl32 = gl32;
  }
}
