package org.civicgis.dto;

import java.time.OffsetDateTime;

public record RoadDetail(long id, String name, String highway, String oneway, int nodeCount, double lengthMeters,
                  OffsetDateTime snapshotAt, String tagsJson) {}
