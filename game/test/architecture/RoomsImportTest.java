package architecture;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Ergänzt {@link ArchitectureRulesTest}: ArchUnit arbeitet auf Bytecode und sieht reine {@code
 * static final}-Konstanten aus {@code rooms} nicht, weil der Compiler sie direkt einsetzt. Dieser
 * Test sucht deshalb im Quelltext nach {@code import rooms.} und meldet jede neue Datei, die nicht
 * in {@link #KNOWN} steht.
 */
class RoomsImportTest {

  private static final List<String> PACKAGES =
      List.of("feature", "escaperoom/foundation", "engine");

  private static final Set<String> KNOWN =
      Set.of(
          "feature/inventory/items/HintItem.java",
          "feature/puzzle/PuzzleMaker.java",
          "feature/puzzle/PuzzlePieceItem.java",
          "engine/network/codec/ShaderComponentCodec.java");

  @Test
  void noNewSourceFileImportsRooms() throws IOException {
    Path source = sourceRoot();
    Set<String> found = new TreeSet<>();
    for (String pkg : PACKAGES) {
      Path dir = source.resolve(pkg);
      if (!Files.isDirectory(dir)) {
        continue;
      }
      try (Stream<Path> files = Files.walk(dir)) {
        files
            .filter(path -> path.toString().endsWith(".java"))
            .filter(RoomsImportTest::importsRooms)
            .forEach(path -> found.add(source.relativize(path).toString().replace('\\', '/')));
      }
    }
    found.removeAll(KNOWN);
    assertTrue(
        found.isEmpty(),
        "Neue Datei(en) mit Zugriff auf rooms: "
            + found
            + " (Zugriff entfernen oder in KNOWN aufnehmen)");
  }

  private static boolean importsRooms(final Path file) {
    try (Stream<String> lines = Files.lines(file)) {
      return lines
          .map(String::strip)
          .anyMatch(
              line -> line.startsWith("import rooms.") || line.startsWith("import static rooms."));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Path sourceRoot() {
    for (Path candidate : List.of(Path.of("src"), Path.of("game", "src"))) {
      if (Files.isDirectory(candidate)) {
        return candidate;
      }
    }
    throw new IllegalStateException("Quellverzeichnis nicht gefunden");
  }
}
