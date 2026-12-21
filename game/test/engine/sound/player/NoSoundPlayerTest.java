package engine.sound.player;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import engine.sound.player.ISoundPlayer.SoundUpdate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import testingUtils.CleanGame;

/** Tests for the {@link NoSoundPlayer} class. */
@CleanGame
public class NoSoundPlayerTest {

  private final NoSoundPlayer player = new NoSoundPlayer();

  private PlayHandle play(long instanceId, Runnable onFinished) {
    return player
        .playWithInstance(instanceId, "test", 0.8f, false, 1f, 0f, onFinished)
        .orElseThrow();
  }

  @Test
  void testPlayReturnsMock() {
    Runnable mockRunnable = mock(Runnable.class);
    Optional<PlayHandle> handle =
        player.playWithInstance(1, "test", 0.8f, false, 1f, 0f, mockRunnable);

    assertTrue(handle.isPresent());
    player.update(0.01f);
    verify(mockRunnable).run();
    PlayHandle playHandle = handle.get();
    assertDoesNotThrow(playHandle::stop);
    assertDoesNotThrow(() -> playHandle.volume(0.5f));
  }

  @Test
  void testUpdateDoesNothing() {
    assertDoesNotThrow(() -> player.update(0.016f));
  }

  @Test
  void testDisposeDoesNothing() {
    assertDoesNotThrow(player::dispose);
  }

  @Test
  void updateFinishesEverySoundOnlyOnce() {
    Runnable first = mock(Runnable.class);
    Runnable second = mock(Runnable.class);
    play(1, first);
    play(2, second);

    player.update(0.01f);
    verify(first).run();
    verify(second).run();
    assertTrue(player.get(1).isEmpty());
    assertTrue(player.get(2).isEmpty());

    player.update(0.01f);
    verifyNoMoreInteractions(first, second);
  }

  @Test
  void getReturnsHandleOfTheGivenSound() {
    PlayHandle first = play(1, null);
    PlayHandle second = play(2, null);

    assertSame(first, player.get(1).orElseThrow());
    assertSame(second, player.get(2).orElseThrow());
    assertTrue(player.get(3).isEmpty());
  }

  @Test
  void handleNeverReportsPlaying() {
    assertFalse(play(1, null).isPlaying());
  }

  @Test
  void updateSoundOnlyKnowsActiveSounds() {
    play(1, null);
    SoundUpdate update =
        SoundUpdate.builder().pan(0.5f, 0.5f).pitch(2f).paused(true).looping(true).build();

    assertTrue(player.updateSound(1, update));
    assertTrue(player.updateSound(1, SoundUpdate.builder().paused(false).build()));
    assertFalse(player.updateSound(2, update));
  }

  @Test
  void stopByInstanceRemovesOnlyTheGivenSound() {
    play(1, null);
    play(2, null);

    assertTrue(player.stopByInstance(1));

    assertTrue(player.get(1).isEmpty());
    assertTrue(player.get(2).isPresent());
    assertFalse(player.stopByInstance(1));
  }

  @Test
  void stopAllIsIgnored() {
    Runnable callback = mock(Runnable.class);
    play(1, callback);

    player.stopAll();

    assertTrue(player.get(1).isPresent());
    verify(callback, never()).run();
  }
}
