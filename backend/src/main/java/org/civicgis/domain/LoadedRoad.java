package org.civicgis.domain;

import tools.jackson.databind.JsonNode;

public record LoadedRoad(RoadMatcher.Road road, String name, JsonNode geometry) {}
