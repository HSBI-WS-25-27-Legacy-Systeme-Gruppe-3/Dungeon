package engine.sound.player;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import engine.sound.player.ISoundPlayer.SoundUpdate;
import org.junit.jupiter.api.Test;
import testingUtils.CleanGame;

/** Tests that a {@link SoundUpdate} only changes the values that are set. */
@CleanGame
public class SoundUpdateTest {

  private final PlayHandle handle = mock(PlayHandle.class);

  @Test
  void emptyUpdateChangesNothing() {
    SoundUpdate.builder().build().applyTo(handle);

    verifyNoInteractions(handle);
  }

  @Test
  void volumeIsAppliedWithoutPan() {
    SoundUpdate.builder().volume(0.3f).build().applyTo(handle);

    verify(handle).volume(0.3f);
    verifyNoMoreInteractions(handle);
  }

  @Test
  void panIsAppliedTogetherWithVolume() {
    SoundUpdate.builder().pan(-0.5f, 0.4f).build().applyTo(handle);

    verify(handle).volume(0.4f);
    verify(handle).pan(-0.5f, 0.4f);
    verifyNoMoreInteractions(handle);
  }

  @Test
  void panWithoutVolumeIsIgnored() {
    SoundUpdate.builder().pan(-0.5f, null).build().applyTo(handle);

    verifyNoInteractions(handle);
  }

  @Test
  void pitchIsApplied() {
    SoundUpdate.builder().pitch(1.5f).build().applyTo(handle);

    verify(handle).pitch(1.5f);
    verifyNoMoreInteractions(handle);
  }

  @Test
  void pausedTruePausesSound() {
    SoundUpdate.builder().paused(true).build().applyTo(handle);

    verify(handle).pause();
    verifyNoMoreInteractions(handle);
  }

  @Test
  void pausedFalseResumesSound() {
    SoundUpdate.builder().paused(false).build().applyTo(handle);

    verify(handle).resume();
    verifyNoMoreInteractions(handle);
  }

  @Test
  void loopingIsApplied() {
    SoundUpdate.builder().looping(true).build().applyTo(handle);

    verify(handle).looping(true);
    verifyNoMoreInteractions(handle);
  }
}
