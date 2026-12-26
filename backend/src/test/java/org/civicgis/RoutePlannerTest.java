package org.civicgis;

import java.util.List;
import org.civicgis.dto.Route;
import org.civicgis.domain.LoadedRoad;
import org.civicgis.domain.RoadMatcher.Coordinate;
import org.civicgis.domain.RoadMatcher.Road;
import org.civicgis.domain.RoutePlanner;
import org.civicgis.domain.RoutePlanner.Turn;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

class RoutePlannerTest {
    private final Coordinate a = new Coordinate(0, 0);
    private final Coordinate b = new Coordinate(.001, 0);
    private final Coordinate c = new Coordinate(.001, .001);
    private final Coordinate d = new Coordinate(.002, .0005);

    private LoadedRoad edge(long id, long from, long to, Coordinate x, Coordinate y, String direction) {
        return new LoadedRoad(new Road(id, direction, List.of(from,to), List.of(x,y)), "test", null);
    }

    @Test
    void cutsSameSegmentAndRespectsDirection() {
        var roads = List.of(edge(10,1,2,a,b,"yes"));
        var x = new Coordinate(.0002, .00001);
        var y = new Coordinate(.0007, 0);
        var route = new RoutePlanner(roads,List.of(),x,y).plan(0);
        assertThat(route.meters()).isCloseTo(55.6, within(.1));
        assertThat(route.start().offsetMeters()).isCloseTo(1.11, within(.01));
        assertThat(route.path()).hasSize(2);
        assertThatThrownBy(() -> new RoutePlanner(roads,List.of(),y,x).plan(0))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(new RoutePlanner(List.of(edge(10,1,2,a,b,"-1")),List.of(),y,x).plan(0).meters())
                .isCloseTo(55.6, within(.1));
    }

    @Test
    void turnRulesForceDetourAndDisconnectedNodesDoNotJoin() {
        var roads = List.of(edge(10,1,2,a,b,"no"),edge(20,2,3,b,c,"no"),
                edge(30,2,4,b,d,"no"),edge(40,4,3,d,c,"no"));
        assertThat(new RoutePlanner(roads,List.of(),a,c).plan(0).path()).containsExactly(a,b,c);
        for (var rule : List.of(new Turn(10,2,20,"no_left_turn"),new Turn(10,2,30,"only_right_turn"))) {
            var route = new RoutePlanner(roads,List.of(rule),a,c).plan(0);
            assertThat(route.path()).containsExactly(a,b,d,c);
            assertThat(route.legs()).extracting("roadId").containsExactly(10L,30L,40L);
        }
        var disconnected = List.of(roads.get(0),edge(20,5,3,b,c,"no"));
        assertThatThrownBy(() -> new RoutePlanner(disconnected,List.of(),a,c).plan(0))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> new RoutePlanner(List.of(),List.of(),a,b))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void bothAlgorithmsRespectLimitsAndRulesWithoutPadding() {
        var e = new Coordinate(.001, -.0003);
        var roads = List.of(edge(1,1,2,a,b,"yes"), edge(2,2,4,b,d,"yes"),
                edge(3,1,3,a,c,"yes"),edge(4,3,4,c,d,"yes"),
                edge(5,1,5,a,e,"yes"),edge(6,5,4,e,d,"yes"));
        for (var algorithm : Route.Algorithm.values()) {
            var planner = new RoutePlanner(roads,List.of(),a,d);
            var r = planner.plan(0,algorithm,3);
            assertThat(r.path()).containsExactly(a,b,d);
            assertThat(r.alternatives()).extracting(Route.Option::path)
                    .containsExactly(List.of(a,e,d),List.of(a,c,d));
            assertThat(planner.plan(0,algorithm,2).alternatives()).hasSize(1);
            var yen = planner.plan(0, algorithm, 3, Route.Strategy.YEN);
            assertThat(yen.alternatives()).isEqualTo(r.alternatives());
            assertThat(yen.expandedNodes()).isPositive();
            assertThat(yen.expandedStates()).isGreaterThanOrEqualTo(yen.expandedNodes());
            assertThat(yen.truncated()).isFalse();
            var rule = new Turn(5,5,6,"no_left_turn");
            var limited = new RoutePlanner(roads,List.of(rule),a,d).plan(0,algorithm,3);
            assertThat(new RoutePlanner(roads,List.of(rule),a,d).plan(0,algorithm,3,Route.Strategy.YEN)
                    .alternatives()).isEqualTo(limited.alternatives());
            assertThat(limited.alternatives()).extracting(Route.Option::path).containsExactly(List.of(a,c,d));
            assertThat(new RoutePlanner(roads.subList(0,2),List.of(),a,d).plan(0,algorithm,3).alternatives()).isEmpty();
        }
    }

    @Test
    void yenKeepsTurnContextAtSpurAndRespectsOneWay() {
        var roads = List.of(edge(10,1,2,a,b,"yes"),edge(20,2,3,b,c,"yes"),
                edge(30,2,4,b,d,"yes"),edge(40,4,3,d,c,"yes"));
        for (var algorithm : Route.Algorithm.values()) {
            var open = new RoutePlanner(roads,List.of(),a,c).plan(0,algorithm,3,Route.Strategy.YEN);
            assertThat(open.alternatives()).extracting(Route.Option::path).containsExactly(List.of(a,b,d,c));
            var rule = new Turn(10,2,30,"no_right_turn");
            var constrained = new RoutePlanner(roads,List.of(rule),a,c).plan(0,algorithm,3,Route.Strategy.YEN);
            assertThat(constrained.alternatives()).isEmpty();
            assertThatThrownBy(() -> new RoutePlanner(roads,List.of(),c,a).plan(0,algorithm,3))
                    .isInstanceOf(ResponseStatusException.class);
        }
    }

    @Test
    void directedGridAgreesWithDijkstra() {
        var roads = new java.util.ArrayList<LoadedRoad>();
        var random = new java.util.Random(21);
        Coordinate[] points = new Coordinate[36];
        for (int i = 0; i < points.length; i++) {
            points[i] = new Coordinate(i % 6 * .001, i / 6 * .001);
            for (int gap : List.of(1,6)) {
                if (i < gap || (gap == 1 && i % 6 == 0)) continue;
                roads.add(edge(roads.size()+1,i-gap+1,i+1,points[i-gap],points[i], random.nextBoolean() ? "yes" : "no"));
            }
        }
        for (int i = 0; i < 18; i++) {
            var planner = new RoutePlanner(roads,List.of(),points[i],points[35]);
            double expected = planner.plan(0).meters();
            for (var algorithm : Route.Algorithm.values())
                assertThat(planner.plan(0,algorithm,1).meters()).isCloseTo(expected,within(.00001));
        }
    }
}
