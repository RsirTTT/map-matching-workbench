package org.civicgis.controller;

import jakarta.validation.Valid;
import org.civicgis.dto.Route;
import org.civicgis.service.RouteService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("postgis")
public class RouteController {
    private final RouteService routes;

    RouteController(RouteService routes) {
        this.routes = routes;
    }

    @PostMapping("/api/routes")
    public Route.Result plan(@Valid @RequestBody Route.Request request) {
        return routes.plan(request);
    }
}
