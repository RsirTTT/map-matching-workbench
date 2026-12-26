package org.civicgis.service.impl;

import java.util.ArrayList;
import java.util.List;
import org.civicgis.domain.LoadedRoad;
import org.civicgis.domain.RoadMatcher;
import org.civicgis.domain.RoadMatcher.Coordinate;
import org.civicgis.dto.RoadMatch.CandidateResult;
import org.civicgis.dto.RoadMatch.Result;
import org.civicgis.dto.RoadMatch.SearchArea;
import org.civicgis.dto.RoadMatch.Window;
import org.civicgis.entity.RoadLinkEntity;
import org.civicgis.mapper.RoadMapper;
import org.civicgis.service.RoadMatchService;
import org.civicgis.validation.Rules;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
@Profile("postgis")
public class RoadMatchServiceImpl implements RoadMatchService {
    private final RoadMapper roads;
    private final JsonMapper json;

    RoadMatchServiceImpl(RoadMapper roads, JsonMapper json) {
        this.json = json;
        this.roads = roads;
    }

    @Override
    public Result match(Window input) {
        List<Coordinate> points = input.points().stream().map(sample -> {
            Rules.point(sample.lon(), sample.lat());
            return new Coordinate(sample.lon(), sample.lat());
        }).toList();
        List<Coordinate> window = recentWindow(points);
        Coordinate current = window.get(window.size() - 1);
        var rows = roads.matchingRoads(searchBounds(window));
        if (rows.size() > 2000) throw Rules.bad("匹配窗口中的路网过密");
        return evaluate(input, current, window, rows.stream().map(row -> toRoad(row, json)).toList());
    }

    private Rules.Bbox searchBounds(List<Coordinate> window) {
        var lon = window.stream().mapToDouble(Coordinate::lon).summaryStatistics();
        var lat = window.stream().mapToDouble(Coordinate::lat).summaryStatistics();
        double margin = 0.006;
        return new Rules.Bbox(lon.getMin() - margin, lat.getMin() - margin,
                lon.getMax() + margin, lat.getMax() + margin);
    }

    // A large GPS jump starts a new window. Never include older points across the gap.
    private List<Coordinate> recentWindow(List<Coordinate> points) {
        Coordinate current = points.get(points.size() - 1);
        int start = points.size() - 1;
        while (start > 0 && Math.abs(points.get(start - 1).lon() - current.lon()) <= 0.006
                && Math.abs(points.get(start - 1).lat() - current.lat()) <= 0.006) start--;
        return points.subList(start, points.size());
    }

    private Result evaluate(Window input, Coordinate current, List<Coordinate> window, List<LoadedRoad> loaded) {
        int radius = input.radiusMeters() == null ? RoadMatcher.DEFAULT_RADIUS_METERS : input.radiusMeters();
        var searchArea = new SearchArea(current, radius);
        double sigma = input.sigmaMeters() == null ? RoadMatcher.DEFAULT_SIGMA_METERS : input.sigmaMeters();
        double beta = input.betaMeters() == null ? RoadMatcher.DEFAULT_BETA_METERS : input.betaMeters();
        var evaluated = new RoadMatcher(current, loaded.stream().map(LoadedRoad::road).toList(),
                radius, sigma, beta).matchCurrent(window);
        if (evaluated.selected() == null) return new Result(null, null, null, null, null, List.of(), 0, searchArea);
        List<CandidateResult> candidates = evaluated.candidates().stream().map(score -> {
            var match = score.match();
            LoadedRoad road = loaded.stream().filter(entry -> entry.road().id() == match.roadId()).findFirst().orElseThrow();
            return new CandidateResult(match.roadId(), road.name(), match.coordinate(), match.offsetMeters(),
                    score.probability(), score.reachable(), road.geometry());
        }).toList();
        CandidateResult selected = candidates.get(0);
        return new Result(selected.roadId(), selected.roadName(), selected.snapped(), selected.offsetMeters(), selected.geometry(),
                candidates, evaluated.pointsUsed(), searchArea);
    }

    static LoadedRoad toRoad(RoadLinkEntity row, JsonMapper json) {
        JsonNode geometry = json.readTree(row.geometryJson());
        var coordinates = new ArrayList<Coordinate>();
        for (JsonNode pair : geometry.path("coordinates")) {
            coordinates.add(new Coordinate(pair.get(0).asDouble(), pair.get(1).asDouble()));
        }
        var road = new RoadMatcher.Road(row.id(), row.direction(), List.of(row.nodes()), List.copyOf(coordinates));
        return new LoadedRoad(road, row.name(), geometry);
    }
}
