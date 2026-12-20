package engine.sound.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.anyFloat;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.backends.lwjgl3.audio.Wav;
import com.badlogic.gdx.files.FileHandle;
import engine.sound.SoundAsset;
import engine.sound.player.ISoundPlayer.SoundUpdate;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import testingUtils.CleanGame;

/** Tests for the {@link GdxSoundPlayer} class. */
@CleanGame
public class GdxSoundPlayerTest {

  private AssetManager mockAssetManager;
  private Sound mockSound;
  private GdxSoundPlayer player;

  @BeforeEach
  void setup() throws Exception {
    mockAssetManager = mock(AssetManager.class);
    mockSound = mock(Sound.class);
    when(mockAssetManager.isLoaded(anyString())).thenReturn(true);
    when(mockAssetManager.get(anyString(), eq(Sound.class))).thenReturn(mockSound);
    when(mockSound.play(anyFloat(), anyFloat(), anyFloat())).thenReturn(1L); // Mock sound ID

    player = spy(new GdxSoundPlayer(mockAssetManager));

    // Manually add test assets using reflection since scanning doesn't find files in test
    setupAssets();
  }

  private void setupAssets() throws NoSuchFieldException, IllegalAccessException {
    Field assetsField = GdxSoundPlayer.class.getDeclaredField("assets");
    assetsField.setAccessible(true);
    @SuppressWarnings("unchecked")
    List<SoundAsset> assets = (List<SoundAsset>) assetsField.get(player);
    assets.add(new SoundAsset("test", "sounds/test.wav", 1962L));
    assets.add(new SoundAsset("loop", "sounds/loop.wav", 3000L));
    assets.add(new SoundAsset("lazy", "sounds/lazy.wav"));

    loadedSounds().put("test", mockSound);
    loadedSounds().put("loop", mockSound);
  }

  @SuppressWarnings("unchecked")
  private Map<String, Sound> loadedSounds() throws NoSuchFieldException, IllegalAccessException {
    Field soundsField = GdxSoundPlayer.class.getDeclaredField("sounds");
    soundsField.setAccessible(true);
    return (Map<String, Sound>) soundsField.get(player);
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
    verify(mockSound).setLooping(1L, true);
  }

  @Test
  void testUpdateFinishesSound() throws Exception {
    // Create a callback to verify it gets called
    Runnable callback = mock(Runnable.class);

    // Play a non-looping sound with known duration (1962ms for "test" sound)
    Optional<PlayHandle> handle =
        player.playWithInstance(4L, "test", 0.5f, false, 1.0f, 0.0f, callback);

    assertTrue(handle.isPresent());
    assertTrue(handle.get().isPlaying());

    // Access activeHandles to verify cleanup
    Field activeHandlesField = GdxSoundPlayer.class.getDeclaredField("activeHandles");
    activeHandlesField.setAccessible(true);
    @SuppressWarnings("unchecked")
    List<PlayHandle> activeHandles = (List<PlayHandle>) activeHandlesField.get(player);

    assertEquals(1, activeHandles.size());

    // Simulate time passing beyond the sound duration (1962ms + 100ms buffer = 2.1 seconds)
    player.update(2.1f);

    // Verify the callback was called
    verify(callback).run();

    // Verify the handle was removed from active handles
    assertEquals(0, activeHandles.size());
  }

  @Test
  void testUpdatePreservesLoopingSounds() throws Exception {
    // Play a looping sound
    Optional<PlayHandle> handle = player.playWithInstance(5L, "loop", 0.6f, true, 1.0f, 0.0f, null);

    assertTrue(handle.isPresent());
    assertTrue(handle.get().isPlaying());

    // Access activeHandles to verify it stays active
    Field activeHandlesField = GdxSoundPlayer.class.getDeclaredField("activeHandles");
    activeHandlesField.setAccessible(true);
    @SuppressWarnings("unchecked")
    List<PlayHandle> activeHandles = (List<PlayHandle>) activeHandlesField.get(player);

    assertEquals(1, activeHandles.size());

    // Update multiple times with significant time passage
    player.update(5.0f);
    player.update(5.0f);
    player.update(5.0f);

    // Verify the looping sound is still active
    assertEquals(1, activeHandles.size());
    assertTrue(handle.get().isPlaying());
  }

  @Test
  void testDispose() {
    player.dispose();
    verify(mockAssetManager).dispose();
  }

  @Test
  void pauseAndResumeAreForwardedToTheSound() {
    play(1L, "test", null);

    assertTrue(player.updateSound(1L, SoundUpdate.builder().paused(true).build()));
    verify(mockSound).pause(1L);
    verify(mockSound, never()).resume(1L);

    assertTrue(player.updateSound(1L, SoundUpdate.builder().paused(false).build()));
    verify(mockSound).resume(1L);
  }

  @Test
  void volumeIsForwardedToTheSound() {
    play(1L, "test", null);

    player.updateSound(1L, SoundUpdate.builder().volume(0.3f).build());

    verify(mockSound).setVolume(1L, 0.3f);
    verify(mockSound, never()).setPan(eq(1L), anyFloat(), anyFloat());
  }

  @Test
  void panIsForwardedToTheSound() {
    play(1L, "test", null);

    player.updateSound(1L, SoundUpdate.builder().pan(-0.5f, 0.4f).build());

    verify(mockSound).setPan(1L, -0.5f, 0.4f);
  }

  @Test
  void panIsIgnoredOnlyForStereoSounds() throws Exception {
    Wav.Sound stereo = mock(Wav.Sound.class);
    when(stereo.getChannels()).thenReturn(2);
    Wav.Sound mono = mock(Wav.Sound.class);
    when(mono.getChannels()).thenReturn(1);
    loadedSounds().put("test", stereo);
    loadedSounds().put("loop", mono);

    play(1L, "test", null).pan(0.5f, 0.4f);
    play(2L, "loop", null).pan(0.5f, 0.4f);

    verify(stereo, never()).setPan(anyLong(), anyFloat(), anyFloat());
    verify(mono).setPan(anyLong(), eq(0.5f), eq(0.4f));
  }

  @Test
  void panOutOfRangeIsRejected() {
    PlayHandle handle = play(1L, "test", null);

    assertThrows(IllegalArgumentException.class, () -> handle.pan(-1.1f, 0.5f));
    assertThrows(IllegalArgumentException.class, () -> handle.pan(1.1f, 0.5f));
    assertThrows(
        IllegalArgumentException.class,
        () -> player.playWithInstance(2L, "test", 0.5f, false, 1.0f, 1.1f, null));
    verify(mockSound, never()).setPan(anyLong(), anyFloat(), anyFloat());
  }

  @Test
  void volumeOutOfRangeIsRejected() {
    assertThrows(
        IllegalArgumentException.class,
        () -> player.playWithInstance(1L, "test", -0.1f, false, 1.0f, 0.0f, null));
    assertThrows(
        IllegalArgumentException.class,
        () -> player.playWithInstance(1L, "test", 1.1f, false, 1.0f, 0.0f, null));
    verify(mockSound, never()).play(anyFloat(), anyFloat(), anyFloat());
  }

  @Test
  void pitchIsUnlimitedOnDesktop() {
    usePlatform(Application.ApplicationType.Desktop);

    player.playWithInstance(1L, "test", 0.5f, false, 3.0f, 0.0f, null);
    player.updateSound(1L, SoundUpdate.builder().pitch(0.1f).build());

    verify(mockSound).play(0.5f, 3.0f, 0.0f);
    verify(mockSound).setPitch(1L, 0.1f);
  }

  @Test
  void pitchIsClampedOnOtherPlatforms() {
    usePlatform(Application.ApplicationType.Android);

    player.playWithInstance(1L, "test", 0.5f, false, 3.0f, 0.0f, null);
    player.updateSound(1L, SoundUpdate.builder().pitch(0.1f).build());

    verify(mockSound).play(0.5f, 2.0f, 0.0f);
    verify(mockSound).setPitch(1L, 0.5f);
  }

  @Test
  void unknownSoundsAreNeitherFoundNorUpdatedNorStopped() {
    PlayHandle handle = play(1L, "test", null);

    assertSame(handle, player.get(1L).orElseThrow());
    assertTrue(player.get(2L).isEmpty());
    assertFalse(player.updateSound(2L, SoundUpdate.builder().paused(true).build()));
    assertFalse(player.stopByInstance(2L));
    verify(mockSound, never()).pause(anyLong());
    verify(mockSound, never()).stop(anyLong());
  }

  @Test
  void stopByInstanceStopsOnlyTheGivenSound() {
    when(mockSound.play(anyFloat(), anyFloat(), anyFloat())).thenReturn(1L, 2L);
    Runnable stoppedCallback = mock(Runnable.class);
    Runnable playingCallback = mock(Runnable.class);
    PlayHandle stopped = play(10L, "test", stoppedCallback);
    PlayHandle playing = play(20L, "test", playingCallback);

    assertTrue(player.stopByInstance(10L));

    verify(mockSound).stop(1L);
    verify(mockSound, never()).stop(2L);
    verify(stoppedCallback).run();
    verify(playingCallback, never()).run();
    assertFalse(stopped.isPlaying());
    assertTrue(playing.isPlaying());
    assertTrue(player.get(10L).isEmpty());
    assertTrue(player.get(20L).isPresent());
  }

  @Test
  void stopAllStopsEverySound() {
    when(mockSound.play(anyFloat(), anyFloat(), anyFloat())).thenReturn(1L, 2L);
    Runnable first = mock(Runnable.class);
    Runnable second = mock(Runnable.class);
    play(10L, "test", first);
    play(20L, "loop", second);

    player.stopAll();

    verify(mockSound).stop(1L);
    verify(mockSound).stop(2L);
    verify(first).run();
    verify(second).run();
    assertTrue(player.get(10L).isEmpty());
    assertTrue(player.get(20L).isEmpty());
  }

  @Test
  void disposeStopsActiveSounds() {
    play(1L, "test", null);

    player.dispose();

    verify(mockSound).stop(1L);
    assertTrue(player.get(1L).isEmpty());
  }

  @Test
  void soundIsLoadedOnlyOnFirstUse() {
    play(1L, "lazy", null);
    play(2L, "lazy", null);

    verify(mockAssetManager).load("sounds/lazy.wav", Sound.class);
    verify(mockAssetManager).finishLoading();
  }

  @Test
  void playReturnsEmptyIfSoundCannotBeLoaded() {
    when(mockAssetManager.get("sounds/lazy.wav", Sound.class)).thenReturn(null);

    assertTrue(player.playWithInstance(1L, "lazy", 0.5f, false, 1.0f, 0.0f, null).isEmpty());
  }

  @Test
  void soundWithUnknownDurationPlaysUntilItIsStopped() {
    Runnable callback = mock(Runnable.class);
    PlayHandle handle = play(1L, "lazy", callback);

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
    return player.playWithInstance(1L, soundName, 0.5f, false, 1.0f, 0.0f, null).isPresent();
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
