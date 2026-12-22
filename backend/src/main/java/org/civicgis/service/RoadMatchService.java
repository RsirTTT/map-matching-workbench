package org.civicgis.service;

import org.civicgis.dto.RoadMatch.Result;
import org.civicgis.dto.RoadMatch.Window;

public interface RoadMatchService {
    Result match(Window input);
}
