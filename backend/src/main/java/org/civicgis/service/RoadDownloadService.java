package org.civicgis.service;

import java.util.UUID;
import org.civicgis.domain.RoadDownload.Progress;
import org.civicgis.domain.RoadDownload.Result;

public interface RoadDownloadService {
    Progress progress(UUID id);

    Result download(String bbox, UUID id, String source, String category);

    String features(String bbox, String category);
}
