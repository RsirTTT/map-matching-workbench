package org.civicgis.service.impl;

import java.util.ArrayList;
import org.civicgis.domain.RoadMatcher.Coordinate;
import org.civicgis.domain.RoutePlanner;
import org.civicgis.dto.Route;
import org.civicgis.mapper.RoadMapper;
import org.civicgis.service.RouteService;
import org.civicgis.validation.Rules;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
@Profile("postgis")
public class RouteServiceImpl implements RouteService {
    private final RoadMapper roads;
    private final JsonMapper json;

    RouteServiceImpl(RoadMapper roads, JsonMapper json) {
        this.roads = roads;
        this.json = json;
    }

    @Override
    public Route.Result plan(Route.Request request) {
        int limit = request.maxRoutes() == null ? 1 : request.maxRoutes();
        if (limit < 1 || limit > 3) throw Rules.bad("路线数量上限应为 1 到 3");
        var algorithm = request.algorithm() == null ? Route.Algorithm.DIJKSTRA : request.algorithm();
        var a = new Coordinate(request.start().lon(), request.start().lat());
        var b = new Coordinate(request.end().lon(), request.end().lat());
        Rules.point(a.lon(), a.lat());
        Rules.point(b.lon(), b.lat());
        if (Math.abs(a.lon() - b.lon()) > .08 || Math.abs(a.lat() - b.lat()) > .08)
            throw Rules.bad("请缩短规划范围，起终点经纬跨度各不超过 0.08°");
        var box = new Rules.Bbox(Math.min(a.lon(), b.lon()) - .01, Math.min(a.lat(), b.lat()) - .01,
                Math.max(a.lon(), b.lon()) + .01, Math.max(a.lat(), b.lat()) + .01);
        var rows = roads.routingRoads(box);
        if (rows.size() > 5000 || rows.stream().mapToLong(row -> row.nodes().length).sum() > 100000)
            throw Rules.bad("局部路网过密，请缩短规划范围");
        var raw = roads.turnRules(box);
        if (raw.size() > 5000) throw Rules.bad("转向规则过多，请缩短规划范围");
        var turns = new ArrayList<RoutePlanner.Turn>();
        for (String row : raw) {
            var rule = json.readTree(row);
            var tags = rule.path("tags");
            var members = rule.path("members");
            String kind = tags.path("restriction").asString("");
            if (tags.has("except") || tags.has("restriction:conditional") || members.size() != 3
                    || !(kind.startsWith("no_") || kind.startsWith("only_"))) continue;
            long from = 0, via = 0, to = 0;
            for (var member : members) {
                long id = member.path("ref").asLong();
                switch (member.path("role").asString() + "/" + member.path("type").asString()) {
                    case "from/way" -> from = id;
                    case "via/node" -> via = id;
                    case "to/way" -> to = id;
                }
            }
            if (from > 0 && via > 0 && to > 0) turns.add(new RoutePlanner.Turn(from, via, to, kind));
        }
        var loaded = rows.stream().map(row -> RoadMatchServiceImpl.toRoad(row, json)).toList();
        return new RoutePlanner(loaded, turns, a, b).plan(raw.size() - turns.size(), algorithm, limit,
                request.strategy() == null ? Route.Strategy.PENALTY : request.strategy());
    }
}
