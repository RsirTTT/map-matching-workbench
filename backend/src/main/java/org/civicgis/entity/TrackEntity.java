package org.civicgis.entity;

import java.time.OffsetDateTime;

// Metadata projection. Point arrays are loaded separately.
public record TrackEntity(long id, String name, int pointCount, OffsetDateTime importedAt, String simulationKey) {}
