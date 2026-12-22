package org.civicgis.entity;

public record RoadLinkEntity(long id, String name, String direction, Long[] nodes, String geometryJson) {}
