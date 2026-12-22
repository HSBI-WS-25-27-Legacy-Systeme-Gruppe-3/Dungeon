package engine.level.loader.parsers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.graphics.Color;
import engine.level.DungeonLevel;
import engine.level.Tile;
import engine.level.utils.Coordinate;
import engine.level.utils.DesignLabel;
import engine.level.utils.LevelElement;
import engine.rendering.Atmosphere;
import engine.utils.Point;
import engine.utils.Tuple;
import feature.entities.deco.Deco;
import feature.prefabs.PrefabInstance;
import feature.prefabs.Region;
import feature.prefabs.types.TorchPrefab;
import feature.prefabs.types.WaterPrefab;
import java.io.BufferedReader;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import testingUtils.CleanGame;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Tests for {@link V3FormatParser} class. */
@CleanGame
public class V3FormatParserTest {

  // default layout:
  //
  // y=2  W F W W
  // y=1  W F E W
  // y=0  W W W W

  private static final String LEVEL_NAME = "v3formatparsertest";

  private static final String LEVEL =
      """
      {
        "version": 3,
        "design": "ICE",
        "layout": ["WFWW", "WFEW", "WWWW"],
        "startTiles": [{ "x": 1, "y": 1 }, { "x": 2, "y": 1 }],
        "namedPoints": { "spawn": { "x": 2.5, "y": 1.5 }, "boss": { "x": 1, "y": 2 } },
        "decorations": [{ "type": "SoulweaverWorkbench", "position": { "x": 1.5, "y": 1.5 } }],
        "prefabs": []
      }
      """;

  private static final ObjectMapper MAPPER = JsonMapper.builder().build();

  private final V3FormatParser parser = new V3FormatParser();
  private DungeonLevel level;

  @BeforeEach
  void setup() {
    LevelElement[][] layout =
        new LevelElement[][] {
          {LevelElement.WALL, LevelElement.WALL, LevelElement.WALL, LevelElement.WALL},
          {LevelElement.WALL, LevelElement.FLOOR, LevelElement.EXIT, LevelElement.WALL},
          {LevelElement.WALL, LevelElement.FLOOR, LevelElement.WALL, LevelElement.WALL},
        };

    level =
        new DungeonLevel(
            layout,
            DesignLabel.FIRE,
            Map.of("spawn", new Point(2.5f, 1.5f)),
            List.of(new Tuple<>(Deco.SoulweaverWorkbench, new Point(1.5f, 1.5f))));
    level.startTiles().add(level.layout()[1][1]);
    level.atmosphere(Atmosphere.Preset.DAYLIGHT, Optional.of(Color.valueOf("a0b0c0")));
    level.addPrefab(new PrefabInstance("torch1", "torch", Map.of()));
  }

  private DungeonLevel parse(String levelData) throws Exception {
    return parser.parseLevel(new BufferedReader(new StringReader(levelData)), LEVEL_NAME);
  }

  private static LevelElement element(DungeonLevel level, int x, int y) {
    return level.layout()[y][x].levelElement();
  }

  private static String level(String layout, String startTiles) {
    return """
        {
          "version": 3,
          "design": "DEFAULT",
          "layout": %s,
          "startTiles": %s,
          "namedPoints": {},
          "decorations": [],
          "prefabs": []
        }
        """
        .formatted(layout, startTiles);
  }

  @Test
  void serializeLevelWithPrefabsHappyPath() {
    String serialized = parser.serializeLevel(level, level.prefabs());
    JsonNode root = MAPPER.readTree(serialized);

    assertEquals(
        List.of(
            "version",
            "design",
            "atmosphere",
            "layout",
            "startTiles",
            "namedPoints",
            "decorations",
            "prefabs"),
        List.copyOf(root.propertyNames()));
    assertEquals(3, root.get("version").intValue());
    assertEquals("FIRE", root.get("design").asText());
    assertEquals("DAYLIGHT", root.get("atmosphere").get("preset").asText());
    assertEquals("a0b0c0", root.get("atmosphere").get("ambient").asText());
    assertEquals(
        List.of("WFWW", "WFEW", "WWWW"),
        root.get("layout").valueStream().map(JsonNode::asText).toList());
    assertEquals(1, root.get("startTiles").size());
    assertEquals(1.0, root.get("startTiles").get(0).get("x").doubleValue());
    assertEquals(1.0, root.get("startTiles").get(0).get("y").doubleValue());
    assertEquals(2.5, root.get("namedPoints").get("spawn").get("x").doubleValue());
    assertEquals(1.5, root.get("namedPoints").get("spawn").get("y").doubleValue());
    assertEquals("SoulweaverWorkbench", root.get("decorations").get(0).get("type").asText());
    assertEquals(1.5, root.get("decorations").get(0).get("position").get("x").doubleValue());
    assertEquals(1, root.get("prefabs").size());
    assertEquals("torch1", root.get("prefabs").get(0).get("name").asText());
    assertEquals("torch", root.get("prefabs").get(0).get("type").asText());
    assertTrue(root.get("prefabs").get(0).get("properties").isObject());
  }

  @Test
  void serializeLevelWithPrefabsNullLevelThrowsIllegalArgumentException() {
    assertThrows(IllegalArgumentException.class, () -> parser.serializeLevel(null, List.of()));
  }

  @Test
  void serializeLevelHappyPath() {
    assertEquals(parser.serializeLevel(level, level.prefabs()), parser.serializeLevel(level));
  }

  @Test
  void serializeLevelNullLevelThrowsIllegalArgumentException() {
    assertThrows(IllegalArgumentException.class, () -> parser.serializeLevel(null));
  }

  @Test
  void parseLevelHappyPath() throws Exception {
    DungeonLevel parsed = parse(LEVEL);

    assertSame(DungeonLevel.class, parsed.getClass());
    assertEquals(DesignLabel.ICE, parsed.baseDesignLabel());
    assertEquals(3, parsed.layout().length);
    assertEquals(4, parsed.layout()[0].length);
    assertEquals(LevelElement.FLOOR, element(parsed, 1, 2));
    assertEquals(LevelElement.EXIT, element(parsed, 2, 1));
    assertEquals(LevelElement.WALL, element(parsed, 1, 0));
    assertEquals(2, parsed.startTiles().size());
    assertEquals(new Coordinate(1, 1), parsed.startTiles().get(0).coordinate());
    assertEquals(new Coordinate(2, 1), parsed.startTiles().get(1).coordinate());
    assertEquals(
        Map.of("spawn", new Point(2.5f, 1.5f), "boss", new Point(1, 2)), parsed.namedPoints());
    assertEquals(1, parsed.decorations().size());
    assertEquals(Deco.SoulweaverWorkbench, parsed.decorations().getFirst().a());
    assertEquals(new Point(1.5f, 1.5f), parsed.decorations().getFirst().b());
    assertEquals(Atmosphere.Preset.NEUTRAL, parsed.atmospherePreset());
    assertTrue(parsed.prefabs().isEmpty());
  }

  @Test
  void parseLevelStartTileWithoutTileThrowsIllegalArgumentException() {
    assertThrows(
        IllegalArgumentException.class,
        () -> parse(LEVEL.replace("{ \"x\": 1, \"y\": 1 }", "{ \"x\": 9, \"y\": 9 }")));
  }

  private static Stream<String> invalidLevels() {
    return Stream.of(
        level("[]", "[]"),
        level("[\"\"]", "[]"),
        level("[1]", "[]"),
        level("[\"WFW\", \"WF\"]", "[]"),
        level("[\"WXW\"]", "[]"),
        level("\"WFW\"", "[]"),
        level("[\"WFW\"]", "{}"),
        level("[\"WFW\"]", "[1]"),
        level("[\"WFW\"]", "[{ \"x\": \"1\", \"y\": 0 }]"),
        level("[\"WFW\"]", "[{ \"x\": 1 }]"),
        level("[\"WFW\"]", "[{ \"x\": 1, \"y\": 0, \"z\": 0 }]"),
        LEVEL.replace("\"ICE\"", "\"LAVA\""),
        LEVEL.replace("\"ICE\"", "1"),
        LEVEL.replace(
            "{ \"spawn\": { \"x\": 2.5, \"y\": 1.5 }, \"boss\": { \"x\": 1, \"y\": 2 } }", "[]"),
        LEVEL.replace("\"spawn\": { \"x\": 2.5, \"y\": 1.5 }", "\" \": { \"x\": 2.5, \"y\": 1.5 }"),
        LEVEL.replace("\"spawn\": { \"x\": 2.5, \"y\": 1.5 }", "\"spawn\": 1"),
        LEVEL.replace("\"SoulweaverWorkbench\"", "\"Unknown\""),
        LEVEL.replace(
            "[{ \"type\": \"SoulweaverWorkbench\", \"position\": { \"x\": 1.5, \"y\": 1.5 } }]",
            "[1]"),
        LEVEL.replace(", \"position\": { \"x\": 1.5, \"y\": 1.5 }", ""),
        LEVEL.replace("\"version\": 3", "\"version\": 2"),
        LEVEL.replace("\"prefabs\": []", "\"prefabs\": [], \"foo\": 1"),
        "[]");
  }

  @ParameterizedTest
  @MethodSource("invalidLevels")
  void parseLevelInvalidDataThrowsIllegalArgumentException(String levelData) {
    assertThrows(IllegalArgumentException.class, () -> parse(levelData));
  }

  @Test
  void parseLevelInvalidJsonThrowsIllegalArgumentException() {
    assertThrows(IllegalArgumentException.class, () -> parse("{ \"version\": 3, "));
  }

  // ---- prefabs ----

  private static final String FIRST_TORCH =
      json("{ 'name': 'first', 'type': 'torch', 'properties': {} }");
  private static final String LAST_TORCH =
      json("{ 'name': 'last', 'type': 'torch', 'properties': {} }");

  // Lets the tests write JSON with single quotes.
  private static String json(String text) {
    return text.replace('\'', '"');
  }

  private DungeonLevel parseWithPrefabs(String... prefabs) throws Exception {
    return parse(
        LEVEL.replace("\"prefabs\": []", "\"prefabs\": [" + String.join(", ", prefabs) + "]"));
  }

  private static List<String> prefabNames(DungeonLevel level) {
    return level.prefabs().stream().map(PrefabInstance::name).toList();
  }

  @Test
  void parseLevelReadsValidPrefabs() throws Exception {
    DungeonLevel parsed =
        parseWithPrefabs(
            json(
                "{ 'name': 'torch1', 'type': 'torch',"
                    + " 'properties': { 'position': { 'x': 1, 'y': 2 } } }"),
            json(
                "{ 'name': 'water1', 'type': 'water', 'properties': { 'region':"
                    + " { 'bottomLeft': { 'x': 0, 'y': 0 }, 'topRight': { 'x': 2, 'y': 3 } } } }"));

    assertEquals(List.of("torch1", "water1"), prefabNames(parsed));
    PrefabInstance torch = parsed.prefabs().get(0);
    assertEquals("torch", torch.type());
    assertEquals(new Point(1, 2), torch.get(TorchPrefab.POSITION));
    assertTrue(torch.get(TorchPrefab.ON));
    PrefabInstance water = parsed.prefabs().get(1);
    assertEquals("water", water.type());
    assertEquals(new Region(new Point(0, 0), new Point(2, 3)), water.get(WaterPrefab.REGION));
  }

  private static Stream<Arguments> invalidPrefabs() {
    return Stream.of(
        Arguments.of("no object", "1"),
        Arguments.of("missing name", "{ 'type': 'torch', 'properties': {} }"),
        Arguments.of("blank name", "{ 'name': ' ', 'type': 'torch', 'properties': {} }"),
        Arguments.of("name is no string", "{ 'name': 1, 'type': 'torch', 'properties': {} }"),
        Arguments.of("missing type", "{ 'name': 'broken', 'properties': {} }"),
        Arguments.of("unknown type", "{ 'name': 'broken', 'type': 'unknown', 'properties': {} }"),
        Arguments.of("missing properties", "{ 'name': 'broken', 'type': 'torch' }"),
        Arguments.of(
            "properties are no object", "{ 'name': 'broken', 'type': 'torch', 'properties': [] }"),
        Arguments.of(
            "unknown field", "{ 'name': 'broken', 'type': 'torch', 'properties': {}, 'foo': 1 }"),
        Arguments.of("missing region", "{ 'name': 'broken', 'type': 'water', 'properties': {} }"),
        Arguments.of(
            "invalid property value",
            "{ 'name': 'broken', 'type': 'torch', 'properties': { 'position': 1 } }"),
        Arguments.of(
            "old Level Hider corners",
            "{ 'name': 'broken', 'type': 'level-hider', 'properties': {"
                + " 'region': { 'bottomLeft': { 'x': 0, 'y': 0 }, 'topRight': { 'x': 1, 'y': 1 } },"
                + " 'firstCorner': { 'x': 0, 'y': 0 } } }"),
        Arguments.of("duplicate name", "{ 'name': 'first', 'type': 'torch', 'properties': {} }"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidPrefabs")
  void parseLevelSkipsInvalidPrefabAndKeepsTheOthers(String reason, String prefab)
      throws Exception {
    DungeonLevel parsed = parseWithPrefabs(FIRST_TORCH, json(prefab), LAST_TORCH);

    assertEquals(List.of("first", "last"), prefabNames(parsed));
  }

  @Test
  void parseLevelKeepsTheFirstOfTwoPrefabsWithTheSameName() throws Exception {
    DungeonLevel parsed =
        parseWithPrefabs(
            json("{ 'name': 'torch', 'type': 'torch', 'properties': { 'on': true } }"),
            json("{ 'name': 'torch', 'type': 'torch', 'properties': { 'on': false } }"));

    assertEquals(1, parsed.prefabs().size());
    assertTrue(parsed.prefabs().getFirst().get(TorchPrefab.ON));
  }

  // ---- atmosphere ----

  private static String withAtmosphere(String atmosphere) {
    return LEVEL.replace("\"version\": 3,", "\"version\": 3, \"atmosphere\": " + atmosphere + ",");
  }

  @Test
  void parseLevelReadsAtmosphere() throws Exception {
    DungeonLevel parsed = parse(withAtmosphere(json("{ 'preset': 'COLD', 'ambient': 'a0b0c0' }")));

    assertEquals(Atmosphere.Preset.COLD, parsed.atmospherePreset());
    assertEquals(Optional.of(Color.valueOf("a0b0c0")), parsed.ambientOverride());
  }

  @Test
  void parseLevelReadsAtmosphereWithoutAmbient() throws Exception {
    DungeonLevel parsed = parse(withAtmosphere(json("{ 'preset': 'COLD' }")));

    assertEquals(Atmosphere.Preset.COLD, parsed.atmospherePreset());
    assertTrue(parsed.ambientOverride().isEmpty());
  }

  @Test
  void parseLevelTreatsNullAtmosphereAsNeutral() throws Exception {
    DungeonLevel parsed = parse(withAtmosphere("null"));

    assertEquals(Atmosphere.Preset.NEUTRAL, parsed.atmospherePreset());
    assertTrue(parsed.ambientOverride().isEmpty());
  }

  private static Stream<String> invalidAtmospheres() {
    return Stream.of(
        "1",
        "{}",
        "{ 'preset': 1 }",
        "{ 'preset': 'UNKNOWN' }",
        "{ 'preset': 'COLD', 'foo': 1 }",
        "{ 'preset': 'COLD', 'ambient': 1 }",
        "{ 'preset': 'COLD', 'ambient': 'red' }",
        "{ 'preset': 'COLD', 'ambient': 'a0b0c0ff' }");
  }

  @ParameterizedTest
  @MethodSource("invalidAtmospheres")
  void parseLevelInvalidAtmosphereThrowsIllegalArgumentException(String atmosphere) {
    String levelData = withAtmosphere(json(atmosphere));

    assertThrows(IllegalArgumentException.class, () -> parse(levelData));
  }

  @Test
  void parseLevelCoordinateOutsideFloatRangeThrowsIllegalArgumentException() {
    String levelData = LEVEL.replace("\"x\": 2.5", "\"x\": 1e40");

    assertThrows(IllegalArgumentException.class, () -> parse(levelData));
  }

  // ---- errors when writing ----

  @Test
  void serializeLevelDuplicatePrefabNamesThrowsIllegalArgumentException() {
    List<PrefabInstance> prefabs =
        List.of(
            new PrefabInstance("torch1", "torch", Map.of()),
            new PrefabInstance("torch1", "torch", Map.of()));

    assertThrows(IllegalArgumentException.class, () -> parser.serializeLevel(level, prefabs));
  }

  @Test
  void serializeLevelUnknownPrefabTypeThrowsIllegalArgumentException() {
    List<PrefabInstance> prefabs = List.of(new PrefabInstance("x", "unknown", Map.of()));

    assertThrows(IllegalArgumentException.class, () -> parser.serializeLevel(level, prefabs));
  }

  @Test
  void serializeLevelEmptyLayoutThrowsIllegalArgumentException() {
    DungeonLevel empty = new DungeonLevel(new Tile[0][0]);

    assertThrows(IllegalArgumentException.class, () -> parser.serializeLevel(empty));
  }

  @Test
  void serializeLevelMissingTileThrowsIllegalArgumentException() {
    level.removeTile(level.layout()[0][0]);

    assertThrows(IllegalArgumentException.class, () -> parser.serializeLevel(level));
  }

  @ParameterizedTest
  @ValueSource(floats = {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY})
  void serializeLevelNonFiniteCoordinateThrowsIllegalArgumentException(float value) {
    level.addNamedPoint("broken", new Point(value, 0));
    assertThrows(IllegalArgumentException.class, () -> parser.serializeLevel(level));

    level.removeNamedPoint("broken");
    level.addDecoration(Deco.SoulweaverVase, new Point(0, value));
    assertThrows(IllegalArgumentException.class, () -> parser.serializeLevel(level));
  }
}
