package org.civicgis;

import java.util.List;
import org.civicgis.domain.RoadMatcher;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.civicgis.domain.RoadMatcher.*;

class RoadMatcherTest {
    @Test
    void previousPointPrefersTheConnectedRoadOverACloserDisconnectedRoad() {
        Coordinate first = new Coordinate(0, 0);
        Coordinate current = new Coordinate(.0008, .00009);
        Road main = new Road(1, "yes", List.of(1L, 2L),
                List.of(new Coordinate(-.0001, 0), new Coordinate(.001, 0)));
        Road isolated = new Road(2, "", List.of(3L, 4L),
                List.of(new Coordinate(.00065, .00009), new Coordinate(.001, .00009)));
        var matcher = new RoadMatcher(first, List.of(main, isolated), DEFAULT_RADIUS_METERS);
        Evaluation single = matcher.matchCurrent(List.of(current));
        assertThat(single.selected().roadId()).isEqualTo(2);
        assertThat(single.candidates().get(0).probability()).isBetween(0.5, 1.0);
        assertThat(single.candidates().stream().mapToDouble(CandidateScore::probability).sum())
                .isCloseTo(1.0, offset(1e-12));

        Evaluation combined = matcher.matchCurrent(List.of(first, current));
        assertThat(combined.pointsUsed()).isEqualTo(2);
        assertThat(combined.candidates()).extracting(CandidateScore::reachable).containsExactly(true, false);
        assertThat(combined.candidates()).extracting(CandidateScore::probability).containsExactly(1.0, 0.0);
        Match matched = combined.selected();
        assertThat(matched.roadId()).isEqualTo(1);
        assertThat(matched.offsetMeters()).isBetween(9.0, 11.0);
    }

    @Test
    void noRoadWithinTheCandidateRadiusLeavesCurrentPointUnmatched() {
        Coordinate origin = new Coordinate(0, 0);
        Road road = new Road(1, "", List.of(1L, 2L),
                List.of(origin, new Coordinate(.001, 0)));
        var matcher = new RoadMatcher(origin, List.of(road), DEFAULT_RADIUS_METERS);
        Evaluation unmatched = matcher.matchCurrent(List.of(origin, new Coordinate(.0005, .001)));
        assertThat(unmatched.selected()).isNull();
        assertThat(unmatched.candidates()).isEmpty();
    }
    @Test
    void configuredRadiusChangesWhetherARoadIsACandidate() {
        Coordinate origin = new Coordinate(0, 0);
        Road road = new Road(1, "", List.of(1L, 2L),
                List.of(new Coordinate(-.001, .0002), new Coordinate(.001, .0002)));
        assertThat(new RoadMatcher(origin, List.of(road), 10).matchCurrent(List.of(origin)).candidates()).isEmpty();
        var result = new RoadMatcher(origin, List.of(road), 40).matchCurrent(List.of(origin));
        assertThat(result.selected().roadId()).isEqualTo(1);
        assertThat(result.selected().offsetMeters()).isBetween(21.0, 24.0);
    }

    @Test
    void scalesControlOffsetAndRoutePenaltiesIndependently() {
        Coordinate start = new Coordinate(0, 0);
        Coordinate junction = new Coordinate(.001, 0);
        Coordinate end = new Coordinate(.001, .001);
        Coordinate current = new Coordinate(.0009, .0001);
        var roads = List.of(new Road(1, "", List.of(1L, 2L), List.of(start, junction)),
                new Road(2, "", List.of(2L, 3L), List.of(junction, end)));
        var pair = List.of(start, current);
        var defaults = new RoadMatcher(start, roads, 60);
        var strict = new RoadMatcher(start, roads, 60, 12, 2);
        assertThat(defaults.matchCurrent(pair)).isEqualTo(new RoadMatcher(start, roads, 60, 12, 15).matchCurrent(pair));
        assertThat(strict.matchCurrent(pair).candidates().get(0).probability())
                .isGreaterThan(defaults.matchCurrent(pair).candidates().get(0).probability());
        var single = List.of(new Coordinate(.0009, 0));
        assertThat(strict.matchCurrent(single)).isEqualTo(defaults.matchCurrent(single));
        assertThat(new RoadMatcher(start, roads, 60, 4.07, 15).matchCurrent(single).candidates().get(0).probability())
                .isGreaterThan(defaults.matchCurrent(single).candidates().get(0).probability());
    }
}
