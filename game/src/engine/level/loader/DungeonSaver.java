package engine.level.loader;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import engine.Game;
import engine.level.DungeonLevel;
import engine.level.elements.ILevel;
import engine.utils.ClipboardUtil;
import engine.utils.logging.DungeonLogger;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * This class is responsible for saving the current state of the dungeon in the game.
 *
 * @see DungeonLoader
 */
public class DungeonSaver {

  private static final DungeonLogger LOGGER = DungeonLogger.getLogger(DungeonSaver.class);

  /**
   * Saves the current dungeon and copies its serialized representation to the system clipboard.
   *
   * @param filePath the path of the file where the level is stored
   */
  public static void saveCurrentDungeon(String filePath) {
    saveCurrentDungeon(filePath, true);
  }

  /**
   * Saves the current dungeon and optionally copies its serialized representation to the clipboard.
   *
   * @param filePath the path of the file where the level is stored
   * @param copyToClipboard whether to copy the serialized level to the clipboard
   */
  public static void saveCurrentDungeon(String filePath, boolean copyToClipboard) {
    ILevel currentLevel = Game.currentLevel().orElse(null);
    if (currentLevel == null) {
      LOGGER.warn("No level to save.");
      return;
    }
    if (!(currentLevel instanceof DungeonLevel dunLevel)) {
      LOGGER.warn("Current level is not a DungeonLevel. Cannot save.");
      return;
    }
    String output = LevelParser.serializeLevel(dunLevel);
    if (copyToClipboard) ClipboardUtil.copyToClipboard(output);
    if (filePath != null && !filePath.isEmpty()) {
      FileHandle file = Gdx.files.local(normalizeLevelFilePath(filePath));

      try {
        saveLevelFile(file, output);
        LOGGER.info("Level successfully saved: {}", file.path());
      } catch (Exception e) {
        LOGGER.error("Failed to save level to {}", file.path(), e);
      }
    }
  }

  static void saveLevelFile(FileHandle target, String content) throws IOException {
    saveLevelFile(
        target,
        content,
        (destination, data) -> {
          try (OutputStreamWriter writer =
              new OutputStreamWriter(
                  Files.newOutputStream(destination.file().toPath()), Charset.defaultCharset())) {
            writer.write(data);
          }
        });
  }

  static void saveLevelFile(FileHandle target, String content, LevelFileWriter writer)
      throws IOException {
    Path targetPath = target.file().toPath().toAbsolutePath();
    Path directory = targetPath.getParent();
    Files.createDirectories(directory);
    Path temporary = Files.createTempFile(directory, ".dungeon-save-", ".tmp");

    try {
      writer.write(new FileHandle(temporary.toFile()), content);
      // Replacing an existing target atomically depends on the file system provider.
      Files.move(temporary, targetPath, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException | RuntimeException | Error failure) {
      try {
        Files.deleteIfExists(temporary);
      } catch (IOException | RuntimeException | Error cleanupFailure) {
        failure.addSuppressed(cleanupFailure);
      }
      throw failure;
    }
  }

  /**
   * Writes the supplied content in full and closes all writing resources before returning. Write
   * and close failures must be propagated to the caller.
   */
  @FunctionalInterface
  interface LevelFileWriter {
    void write(FileHandle destination, String content) throws IOException;
  }

  /**
   * Converts a user-provided path into the level file path used by the saver.
   *
   * <p>The existing filename extension is replaced with {@code .level}. If the filename does not
   * already contain an underscore suffix, {@code _1} is added before the extension.
   *
   * @param filePath the user-provided file path
   * @return the normalized level file path
   */
  public static String normalizeLevelFilePath(String filePath) {
    int lastSeparator = Math.max(filePath.lastIndexOf('/'), filePath.lastIndexOf('\\'));
    int extensionStart = filePath.lastIndexOf('.');
    String pathWithoutExtension =
        extensionStart > lastSeparator ? filePath.substring(0, extensionStart) : filePath;
    int lastUnderscore = pathWithoutExtension.lastIndexOf('_');
    if (lastUnderscore <= lastSeparator) {
      pathWithoutExtension += "_1";
    }
    return pathWithoutExtension + ".level";
  }
}
