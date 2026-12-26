package org.civicgis.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.civicgis.domain.RoadMatcher.Coordinate;
import org.civicgis.domain.RoadMatcher.Match;

public final class Route {
    private Route() {}

    public enum Algorithm { DIJKSTRA, ASTAR, BI_DIJKSTRA, BI_ASTAR }
    public enum Strategy { PENALTY, YEN }
    public record Request(@NotNull @Valid RoadMatch.Sample start, @NotNull @Valid RoadMatch.Sample end,
                          Algorithm algorithm, Integer maxRoutes, Strategy strategy) {
        public Request(RoadMatch.Sample start, RoadMatch.Sample end) {
            this(start, end, Algorithm.DIJKSTRA, 1, Strategy.PENALTY);
        }
    }
    public record Option(double meters, List<Coordinate> path, List<Leg> legs) {}
    public record Leg(long roadId, String name, double meters) {}
    public record Result(Match start, Match end, double meters, List<Coordinate> path, List<Leg> legs,
                         int appliedRules, int unsupportedRules, List<Option> alternatives,
                         double searchMillis, int expandedStates, int expandedNodes, boolean truncated) {}
}
