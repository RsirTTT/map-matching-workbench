package org.civicgis.service;

import java.util.Optional;
import org.civicgis.dto.BasemapCredentials;

public interface BasemapKeyService {
    Optional<BasemapCredentials> load(String provider);

    void save(String provider, BasemapCredentials input);

    void delete(String provider);
}
