package engine.utils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class IntersectionsTest {

  @ParameterizedTest
  @CsvSource({
    "-1, 1, 3, 1",
    "3, 1, -1, 1",
    "1, -1, 1, 3",
    "1, 3, 1, -1",
    "-1, -1, 3, 3",
    "-1, 3, 3, -1"
  })
  void detectsLineCrossingRectangle(float x1, float y1, float x2, float y2) {
    assertTrue(Intersections.rectCollidesLine(0, 0, 2, 2, new Point(x1, y1), new Point(x2, y2)));
  }

  @ParameterizedTest
  @CsvSource({"-3, 0.5, -1, 1.5", "-1, 1.5, 1, 3.5", "0, 3, 2, 3"})
  void rejectsLineOutsideRectangle(float x1, float y1, float x2, float y2) {
    assertFalse(Intersections.rectCollidesLine(0, 0, 2, 2, new Point(x1, y1), new Point(x2, y2)));
  }

  @ParameterizedTest
  @CsvSource({"1, 1, 3, 1", "3, 1, 1, 1", "0.5, 0.5, 1.5, 1.5"})
  void detectsLineWithEndpointInsideRectangle(float x1, float y1, float x2, float y2) {
    assertTrue(Intersections.rectCollidesLine(0, 0, 2, 2, new Point(x1, y1), new Point(x2, y2)));
  }
}
