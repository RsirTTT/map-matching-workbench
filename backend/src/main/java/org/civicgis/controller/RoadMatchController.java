package org.civicgis.controller;

import jakarta.validation.Valid;
import org.civicgis.dto.RoadMatch.Result;
import org.civicgis.dto.RoadMatch.Window;
import org.civicgis.service.RoadMatchService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("postgis")
public class RoadMatchController {
    private final RoadMatchService service;

    RoadMatchController(RoadMatchService service) {
        this.service = service;
    }

    @PostMapping("/api/roads/match")
    public Result match(@Valid @RequestBody Window input) {
        return service.match(input);
    }
}
