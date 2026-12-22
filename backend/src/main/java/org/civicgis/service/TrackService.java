package org.civicgis.service;

import java.util.List;
import org.civicgis.dto.Track.Summary;
import org.civicgis.dto.Track.Upload;

public interface TrackService {
    Summary save(Upload input);

    List<Summary> list(Long before, Boolean simulated);

    String samples(long id);
}
