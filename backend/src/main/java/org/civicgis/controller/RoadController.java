package org.civicgis.controller;

import org.civicgis.dto.RoadDetail;
import org.civicgis.service.RoadService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("postgis")
public class RoadController {
    private final RoadService roads;

    RoadController(RoadService roads) {
        this.roads = roads;
    }

    @GetMapping("/api/roads/{id}")
    public RoadDetail detail(@PathVariable long id) {
        return roads.detail(id);
    }

    @GetMapping(value = "/api/roads", produces = "application/geo+json")
    public String viewport(@RequestParam String bbox, @RequestParam(required = false) Long after,
                           @RequestParam(defaultValue = "400") int limit) {
        return roads.viewport(bbox, after, limit);
    }
}
