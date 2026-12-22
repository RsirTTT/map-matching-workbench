package org.civicgis.service;

import org.civicgis.dto.RoadDetail;

public interface RoadService {
    RoadDetail detail(long id);

    String viewport(String bbox, Long after, int limit);
}
