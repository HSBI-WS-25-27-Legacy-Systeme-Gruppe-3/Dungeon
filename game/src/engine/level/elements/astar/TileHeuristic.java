package engine.level.elements.astar;

import com.badlogic.gdx.ai.pfa.Heuristic;
import engine.level.Tile;

/**
 * @author Marti Stuwe
 */
public class TileHeuristic implements Heuristic<Tile> {

  /**
   * Heuristic used by the pathfinding algorithm.
   *
   * @param start From
   * @param goal To
   * @return Manhattan Distance between from and to tile
   * @throws IllegalArgumentException if {@code start} or {@code goal} is null
   */
  @Override
  public float estimate(Tile start, Tile goal) {
    if (start == null || goal == null) {
      throw new IllegalArgumentException("start and goal must not be null");
    }
    return start.distance(goal);
  }
}
