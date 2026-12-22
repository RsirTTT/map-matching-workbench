package org.civicgis.service.impl;

import org.civicgis.dto.RoadDetail;
import org.civicgis.mapper.RoadMapper;
import org.civicgis.service.RoadService;
import org.civicgis.validation.Rules;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("postgis")
public class RoadServiceImpl implements RoadService {
    private final RoadMapper roads;

    RoadServiceImpl(RoadMapper roads) {
        this.roads = roads;
    }

    @Override
    public RoadDetail detail(long id) {
        Rules.cursor(id);
        return roads.detail(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到路段"));
    }

    @Override
    public String viewport(String bbox, Long after, int limit) {
        Rules.Bbox extent = Rules.Bbox.parse(bbox);
        Rules.cursor(after);
        Rules.limit(limit, 400);
        return roads.viewport(extent, after, limit);
    }
}
