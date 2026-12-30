package engine.sound.player;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.anyFloat;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.endsWith;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.backends.lwjgl3.audio.Wav;
import com.badlogic.gdx.files.FileHandle;
import engine.sound.player.ISoundPlayer.SoundUpdate;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import testingUtils.CleanGame;

/** Tests for the {@link GdxSoundPlayer} class. */
@CleanGame
public class GdxSoundPlayerTest {

  // The ids of the player and of libGDX differ, so that a test fails if they are mixed up.
  private static final long INSTANCE_ID = 1L;
  private static final long OTHER_INSTANCE_ID = 2L;
  private static final long SOUND_ID = 100L;
  private static final long OTHER_SOUND_ID = 200L;

  private AssetManager mockAssetManager;
  private Sound mockSound;
  private GdxSoundPlayer player;

  @BeforeEach
  void setup(@TempDir Path assetDir) throws IOException {
    mockAssetManager = mock(AssetManager.class);
    mockSound = mock(Sound.class);
    when(mockAssetManager.isLoaded(anyString())).thenReturn(true);
    when(mockAssetManager.get(anyString(), eq(Sound.class))).thenReturn(mockSound);
    when(mockSound.play(anyFloat(), anyFloat(), anyFloat())).thenReturn(SOUND_ID);

    // "test" and "loop" last 1962 ms, the duration of the empty file is unknown.
    writeFiles(assetDir, "sounds/unknownDuration.wav");
    copyTestSound(assetDir.resolve("sounds/test.wav"));
    copyTestSound(assetDir.resolve("sounds/loop.wav"));
    useAssetDirectory(assetDir);
    player = spy(new GdxSoundPlayer(mockAssetManager));
  }

  private static void copyTestSound(Path target) throws IOException {
    try (InputStream sound = GdxSoundPlayerTest.class.getResourceAsStream("/sounds/test.wav")) {
      java.nio.file.Files.copy(sound, target);
    }
  }

  private void useSoundForAsset(String path, Sound sound) {
    when(mockAssetManager.get(endsWith(path), eq(Sound.class))).thenReturn(sound);
  }

  private PlayHandle play(long instanceId, String soundName, Runnable onFinished) {
    return player
        .playWithInstance(instanceId, soundName, 0.5f, false, 1.0f, 0.0f, onFinished)
        .orElseThrow();
  }

  private static void usePlatform(Application.ApplicationType type) {
    Gdx.app = mock(Application.class);
    when(Gdx.app.getType()).thenReturn(type);
  }

  @Test
  void testPlayValidSound() {
    // Play a sound with valid parameters
    Optional<PlayHandle> handle =
        player.playWithInstance(1L, "test", 0.7f, false, 1.0f, 0.0f, null);

    // Verify the handle is present and the sound was played
    assertTrue(handle.isPresent());
    assertTrue(handle.get().isPlaying());
    verify(mockSound).play(0.7f, 1.0f, 0.0f);
  }

  @Test
  void testPlayNonExistentSound() {
    // Try to play a sound that doesn't exist
    Optional<PlayHandle> handle =
        player.playWithInstance(2L, "nonexistent", 0.5f, false, 1.0f, 0.0f, null);

    // Verify no handle is returned
    assertFalse(handle.isPresent());
    // Verify sound.play() was never called
    verify(mockSound, never()).play(anyFloat(), anyFloat(), anyFloat());
  }

  @Test
  void testPlayLoopingSound() {
    // Play a sound with looping enabled
    Optional<PlayHandle> handle = player.playWithInstance(3L, "loop", 0.8f, true, 1.0f, 0.0f, null);

    // Verify the handle is present and playing
    assertTrue(handle.isPresent());
    assertTrue(handle.get().isPlaying());

    // Verify sound.play() was called
    verify(mockSound).play(0.8f, 1.0f, 0.0f);
    // Verify looping was set to true
    verify(mockSound).setLooping(SOUND_ID, true);
  }

  @Test
  void testUpdateFinishesSound() {
    // Create a callback to verify it gets called
    Runnable callback = mock(Runnable.class);

    // Play a non-looping sound with known duration (1962ms for "test" sound)
    Optional<PlayHandle> handle =
        player.playWithInstance(4L, "test", 0.5f, false, 1.0f, 0.0f, callback);

    assertTrue(handle.isPresent());
    assertTrue(handle.get().isPlaying());
    assertTrue(player.get(4L).isPresent());

    // Simulate time passing beyond the sound duration (1962ms + 100ms buffer = 2.1 seconds)
    player.update(2.1f);

    // Verify the callback was called
    verify(callback).run();

    // Verify the player no longer knows the sound
    assertTrue(player.get(4L).isEmpty());
  }

  @Test
  void testUpdatePreservesLoopingSounds() {
    // Play a looping sound
    Optional<PlayHandle> handle = player.playWithInstance(5L, "loop", 0.6f, true, 1.0f, 0.0f, null);

    assertTrue(handle.isPresent());
    assertTrue(handle.get().isPlaying());
    assertTrue(player.get(5L).isPresent());

    // Update multiple times with significant time passage
    player.update(5.0f);
    player.update(5.0f);
    player.update(5.0f);

    // Verify the looping sound is still active
    assertTrue(player.get(5L).isPresent());
    assertTrue(handle.get().isPlaying());
  }

  @Test
  void testDispose() {
    player.dispose();
    verify(mockAssetManager).dispose();
  }

  @Test
  void pauseAndResumeAreForwardedToTheSound() {
    play(INSTANCE_ID, "test", null);

    assertTrue(player.updateSound(INSTANCE_ID, SoundUpdate.builder().paused(true).build()));
    verify(mockSound).pause(SOUND_ID);
    verify(mockSound, never()).resume(anyLong());

    assertTrue(player.updateSound(INSTANCE_ID, SoundUpdate.builder().paused(false).build()));
    verify(mockSound).resume(SOUND_ID);
  }

  @Test
  void volumeIsForwardedToTheSound() {
    play(INSTANCE_ID, "test", null);

    player.updateSound(INSTANCE_ID, SoundUpdate.builder().volume(0.3f).build());

    verify(mockSound).setVolume(SOUND_ID, 0.3f);
    verify(mockSound, never()).setPan(anyLong(), anyFloat(), anyFloat());
  }

  @Test
  void panIsForwardedToTheSound() {
    play(INSTANCE_ID, "test", null);

    player.updateSound(INSTANCE_ID, SoundUpdate.builder().pan(-0.5f, 0.4f).build());

    verify(mockSound).setPan(SOUND_ID, -0.5f, 0.4f);
  }

  @Test
  void panIsIgnoredOnlyForStereoSounds() {
    Wav.Sound stereo = mock(Wav.Sound.class);
    when(stereo.getChannels()).thenReturn(2);
    Wav.Sound mono = mock(Wav.Sound.class);
    when(mono.getChannels()).thenReturn(1);
    when(mono.play(anyFloat(), anyFloat(), anyFloat())).thenReturn(SOUND_ID);
    useSoundForAsset("sounds/test.wav", stereo);
    useSoundForAsset("sounds/loop.wav", mono);

    play(INSTANCE_ID, "test", null).pan(0.5f, 0.4f);
    play(OTHER_INSTANCE_ID, "loop", null).pan(0.5f, 0.4f);

    verify(stereo, never()).setPan(anyLong(), anyFloat(), anyFloat());
    verify(mono).setPan(SOUND_ID, 0.5f, 0.4f);
  }

  @Test
  void panOutOfRangeIsRejected() {
    PlayHandle handle = play(INSTANCE_ID, "test", null);

    assertThrows(IllegalArgumentException.class, () -> handle.pan(-1.1f, 0.5f));
    assertThrows(IllegalArgumentException.class, () -> handle.pan(1.1f, 0.5f));
    assertThrows(
        IllegalArgumentException.class,
        () -> player.playWithInstance(OTHER_INSTANCE_ID, "test", 0.5f, false, 1.0f, 1.1f, null));
    verify(mockSound, never()).setPan(anyLong(), anyFloat(), anyFloat());
  }

  @Test
  void volumeOutOfRangeIsRejected() {
    assertThrows(
        IllegalArgumentException.class,
        () -> player.playWithInstance(INSTANCE_ID, "test", -0.1f, false, 1.0f, 0.0f, null));
    assertThrows(
        IllegalArgumentException.class,
        () -> player.playWithInstance(INSTANCE_ID, "test", 1.1f, false, 1.0f, 0.0f, null));
    verify(mockSound, never()).play(anyFloat(), anyFloat(), anyFloat());
  }

  @Test
  void pitchIsUnlimitedOnDesktop() {
    usePlatform(Application.ApplicationType.Desktop);

    player.playWithInstance(INSTANCE_ID, "test", 0.5f, false, 3.0f, 0.0f, null);
    player.updateSound(INSTANCE_ID, SoundUpdate.builder().pitch(0.1f).build());

    verify(mockSound).play(0.5f, 3.0f, 0.0f);
    verify(mockSound).setPitch(SOUND_ID, 0.1f);
  }

  @Test
  void pitchIsClampedOnOtherPlatforms() {
    usePlatform(Application.ApplicationType.Android);

    player.playWithInstance(INSTANCE_ID, "test", 0.5f, false, 3.0f, 0.0f, null);
    player.updateSound(INSTANCE_ID, SoundUpdate.builder().pitch(0.1f).build());

    verify(mockSound).play(0.5f, 2.0f, 0.0f);
    verify(mockSound).setPitch(SOUND_ID, 0.5f);
  }

  @Test
  void unknownSoundsAreNeitherFoundNorUpdatedNorStopped() {
    PlayHandle handle = play(INSTANCE_ID, "test", null);

    assertSame(handle, player.get(INSTANCE_ID).orElseThrow());
    assertTrue(player.get(OTHER_INSTANCE_ID).isEmpty());
    assertFalse(player.updateSound(OTHER_INSTANCE_ID, SoundUpdate.builder().paused(true).build()));
    assertFalse(player.stopByInstance(OTHER_INSTANCE_ID));
    verify(mockSound, never()).pause(anyLong());
    verify(mockSound, never()).stop(anyLong());
  }

  @Test
  void stopByInstanceStopsOnlyTheGivenSound() {
    when(mockSound.play(anyFloat(), anyFloat(), anyFloat())).thenReturn(SOUND_ID, OTHER_SOUND_ID);
    Runnable stoppedCallback = mock(Runnable.class);
    Runnable playingCallback = mock(Runnable.class);
    PlayHandle stopped = play(INSTANCE_ID, "test", stoppedCallback);
    PlayHandle playing = play(OTHER_INSTANCE_ID, "test", playingCallback);

    assertTrue(player.stopByInstance(INSTANCE_ID));

    verify(mockSound).stop(SOUND_ID);
    verify(mockSound, never()).stop(OTHER_SOUND_ID);
    verify(stoppedCallback).run();
    verify(playingCallback, never()).run();
    assertFalse(stopped.isPlaying());
    assertTrue(playing.isPlaying());
    assertTrue(player.get(INSTANCE_ID).isEmpty());
    assertTrue(player.get(OTHER_INSTANCE_ID).isPresent());
  }

  @Test
  void stopAllStopsEverySound() {
    when(mockSound.play(anyFloat(), anyFloat(), anyFloat())).thenReturn(SOUND_ID, OTHER_SOUND_ID);
    Runnable first = mock(Runnable.class);
    Runnable second = mock(Runnable.class);
    play(INSTANCE_ID, "test", first);
    play(OTHER_INSTANCE_ID, "loop", second);

    player.stopAll();

    verify(mockSound).stop(SOUND_ID);
    verify(mockSound).stop(OTHER_SOUND_ID);
    verify(first).run();
    verify(second).run();
    assertTrue(player.get(INSTANCE_ID).isEmpty());
    assertTrue(player.get(OTHER_INSTANCE_ID).isEmpty());
  }

  @Test
  void disposeStopsActiveSounds() {
    play(INSTANCE_ID, "test", null);

    player.dispose();

    verify(mockSound).stop(SOUND_ID);
    assertTrue(player.get(INSTANCE_ID).isEmpty());
  }

  @Test
  void soundIsLoadedOnlyOnFirstUse() {
    verifyNoInteractions(mockAssetManager);

    play(INSTANCE_ID, "test", null);
    verify(mockAssetManager).load(endsWith("sounds/test.wav"), eq(Sound.class));
    verify(mockAssetManager).finishLoading();

    clearInvocations(mockAssetManager);
    play(OTHER_INSTANCE_ID, "test", null);
    verifyNoInteractions(mockAssetManager);
  }

  @Test
  void playReturnsEmptyIfSoundCannotBeLoaded() {
    useSoundForAsset("sounds/test.wav", null);

    assertTrue(
        player.playWithInstance(INSTANCE_ID, "test", 0.5f, false, 1.0f, 0.0f, null).isEmpty());
  }

  @Test
  void soundWithUnknownDurationPlaysUntilItIsStopped() {
    Runnable callback = mock(Runnable.class);
    PlayHandle handle = play(INSTANCE_ID, "unknownDuration", callback);

    player.update(1000f);
    assertTrue(handle.isPlaying());
    verify(callback, never()).run();

    handle.stop();
    assertFalse(handle.isPlaying());
    verify(callback).run();
  }

  @Test
  void desktopFindsSoundsInTheAssetList(@TempDir Path assetDir) throws IOException {
    writeFiles(assetDir, "sounds/listed.wav", "sounds/unlisted.wav", "textures/picture.wav");
    java.nio.file.Files.writeString(
        assetDir.resolve("internal_assets.txt"),
        "sounds/listed.wav\nsounds/missing.wav\ntextures/picture.wav\n");
    useAssetDirectory(assetDir);
    usePlatform(Application.ApplicationType.Desktop);

    GdxSoundPlayer scanned = new GdxSoundPlayer(mockAssetManager);

    assertTrue(canPlay(scanned, "listed"));
    assertFalse(canPlay(scanned, "unlisted"));
    assertFalse(canPlay(scanned, "missing"));
    assertFalse(canPlay(scanned, "picture"));
  }

  @Test
  void otherPlatformsFindSoundsInTheSoundDirectory(@TempDir Path assetDir) throws IOException {
    writeFiles(assetDir, "sounds/first.wav", "sounds/nested/second.wav", "sounds/readme.txt");
    useAssetDirectory(assetDir);
    usePlatform(Application.ApplicationType.Android);

    GdxSoundPlayer scanned = new GdxSoundPlayer(mockAssetManager);

    assertTrue(canPlay(scanned, "first"));
    assertTrue(canPlay(scanned, "second"));
    assertFalse(canPlay(scanned, "readme"));
  }

  @Test
  void desktopUsesTheSoundDirectoryWithoutAssetList(@TempDir Path assetDir) throws IOException {
    writeFiles(assetDir, "sounds/first.wav");
    useAssetDirectory(assetDir);
    usePlatform(Application.ApplicationType.Desktop);

    assertTrue(canPlay(new GdxSoundPlayer(mockAssetManager), "first"));
  }

  private static boolean canPlay(GdxSoundPlayer player, String soundName) {
    return player
        .playWithInstance(INSTANCE_ID, soundName, 0.5f, false, 1.0f, 0.0f, null)
        .isPresent();
  }

  private static void writeFiles(Path directory, String... names) throws IOException {
    for (String name : names) {
      Path file = directory.resolve(name);
      java.nio.file.Files.createDirectories(file.getParent());
      java.nio.file.Files.write(file, new byte[0]);
    }
  }

  private static void useAssetDirectory(Path directory) {
    Gdx.files = mock(Files.class);
    when(Gdx.files.internal(anyString()))
        .thenAnswer(
            call -> new FileHandle(directory.resolve(call.<String>getArgument(0)).toFile()));
  }
}
