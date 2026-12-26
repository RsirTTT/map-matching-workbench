package org.civicgis.controller;

import java.util.UUID;
import org.civicgis.domain.RoadDownload.Progress;
import org.civicgis.domain.RoadDownload.Result;
import org.civicgis.service.RoadDownloadService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("postgis")
public class RoadDownloadController {
    private final RoadDownloadService service;

    RoadDownloadController(RoadDownloadService service) {
        this.service = service;
    }

    @GetMapping(value = "/api/roads/download/progress", headers = "X-Map-Client=local")
    public Progress progress(@RequestParam UUID id) {
        return service.progress(id);
    }

    @GetMapping(value = "/api/map-features", produces = "application/geo+json")
    public String features(@RequestParam String bbox, @RequestParam String category) {
        return service.features(bbox, category);
    }

    @PostMapping(value = "/api/roads/download", headers = "X-Map-Client=local")
    public Result download(@RequestParam String bbox, @RequestParam(required = false) UUID id,
                           @RequestParam(defaultValue = "global") String source,
                           @RequestParam(defaultValue = "roads") String category) {
        return service.download(bbox, id, source, category);
    }
}
