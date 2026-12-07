package engine.level.loader;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.files.FileHandle;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DungeonSaverFileWriteTest {

  @TempDir Path tempDir;

  @Test
  void replacesExistingFileContentCompletely() throws IOException {
    Path target = tempDir.resolve("saved_1.level");
    Charset charset = Charset.defaultCharset();
    Files.writeString(target, "previous level with more content\n", charset);
    String replacement = "new level\n";

    DungeonSaver.saveLevelFile(new FileHandle(target.toFile()), replacement);

    assertEquals(replacement, Files.readString(target, charset));
  }

  @Test
  void preservesExistingFileWhenWritingFails() throws IOException {
    Path target = tempDir.resolve("saved_1.level");
    Files.writeString(target, "original level content", StandardCharsets.UTF_8);
    byte[] originalBytes = Files.readAllBytes(target);
    IOException writeFailure = new IOException("Injected failure after writing partial content");

    IOException thrown =
        assertThrows(
            IOException.class,
            () ->
                DungeonSaver.saveLevelFile(
                    new FileHandle(target.toFile()),
                    "new level content",
                    (destination, content) -> {
                      try (OutputStream stream =
                          Files.newOutputStream(destination.file().toPath())) {
                        stream.write(content.substring(0, 3).getBytes(StandardCharsets.UTF_8));
                        stream.flush();
                        throw writeFailure;
                      }
                    }));

    assertSame(writeFailure, thrown);
    byte[] actualBytes = Files.readAllBytes(target);
    assertArrayEquals(
        originalBytes,
        actualBytes,
        () -> "Content after the failed save: " + new String(actualBytes, StandardCharsets.UTF_8));
  }

  @Test
  void createsNewLevelFile() throws IOException {
    Path target = tempDir.resolve("new_1.level");

    DungeonSaver.saveLevelFile(new FileHandle(target.toFile()), "new level");

    assertEquals("new level", Files.readString(target, Charset.defaultCharset()));
  }

  @Test
  void createsMissingParentDirectories() throws IOException {
    Path target = tempDir.resolve("levels").resolve("chapter").resolve("new_1.level");

    DungeonSaver.saveLevelFile(new FileHandle(target.toFile()), "new level");

    assertTrue(Files.isDirectory(target.getParent()));
    assertTrue(Files.isRegularFile(target));
  }

  @Test
  void removesTemporaryFileAfterSuccessfulSave() throws IOException {
    Path target = tempDir.resolve("saved_1.level");
    Files.writeString(target, "original level");

    DungeonSaver.saveLevelFile(new FileHandle(target.toFile()), "new level");

    assertOnlyEntry(target);
  }

  @Test
  void removesTemporaryFileAfterWriteFailure() throws IOException {
    Path target = tempDir.resolve("saved_1.level");
    byte[] originalBytes = "original level".getBytes(StandardCharsets.UTF_8);
    Files.write(target, originalBytes);
    IOException writeFailure = new IOException("Injected write failure");

    IOException thrown =
        assertThrows(
            IOException.class,
            () ->
                DungeonSaver.saveLevelFile(
                    new FileHandle(target.toFile()),
                    "new level",
                    (destination, content) -> {
                      try (OutputStream stream =
                          Files.newOutputStream(destination.file().toPath())) {
                        stream.write(content.charAt(0));
                        stream.flush();
                        throw writeFailure;
                      }
                    }));

    assertSame(writeFailure, thrown);
    assertArrayEquals(originalBytes, Files.readAllBytes(target));
    assertOnlyEntry(target);
  }

  @Test
  void preservesExistingFileWhenClosingFails() throws IOException {
    Path target = tempDir.resolve("saved_1.level");
    byte[] originalBytes = "original level".getBytes(StandardCharsets.UTF_8);
    Files.write(target, originalBytes);
    IOException closeFailure = new IOException("Injected close failure");

    IOException thrown =
        assertThrows(
            IOException.class,
            () ->
                DungeonSaver.saveLevelFile(
                    new FileHandle(target.toFile()),
                    "new level",
                    (destination, content) -> {
                      try (OutputStream stream =
                          new FilterOutputStream(
                              Files.newOutputStream(destination.file().toPath())) {
                            @Override
                            public void close() throws IOException {
                              super.close();
                              throw closeFailure;
                            }
                          }) {
                        stream.write(content.getBytes(StandardCharsets.UTF_8));
                        stream.flush();
                      }
                    }));

    assertSame(closeFailure, thrown);
    assertArrayEquals(originalBytes, Files.readAllBytes(target));
  }

  @Test
  void cleansUpTemporaryFileWhenMoveFails() throws IOException {
    Path target = Files.createDirectory(tempDir.resolve("saved_1.level"));
    Path marker = target.resolve("keep.txt");
    byte[] originalBytes = "keep me".getBytes(StandardCharsets.UTF_8);
    Files.write(marker, originalBytes);
    List<Path> writtenFiles = new ArrayList<>();

    assertThrows(
        IOException.class,
        () ->
            DungeonSaver.saveLevelFile(
                new FileHandle(target.toFile()),
                "new level",
                (destination, content) ->
                    writtenFiles.add(Files.writeString(destination.file().toPath(), content))));

    assertEquals(1, writtenFiles.size(), "Writing must succeed before the move fails");
    assertArrayEquals(originalBytes, Files.readAllBytes(marker));
    assertOnlyEntry(marker);
    assertOnlyEntry(target);
  }

  private static void assertOnlyEntry(Path expected) throws IOException {
    try (var entries = Files.list(expected.getParent())) {
      assertEquals(List.of(expected), entries.toList());
    }
  }
}
