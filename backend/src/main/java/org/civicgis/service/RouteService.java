package org.civicgis.service;

import org.civicgis.dto.Route;

public interface RouteService {
    Route.Result plan(Route.Request request);
}
