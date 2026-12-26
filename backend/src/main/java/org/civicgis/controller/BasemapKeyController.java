package org.civicgis.controller;

import java.util.List;
import org.civicgis.dto.BasemapCredentials;
import org.civicgis.service.BasemapKeyService;
import org.civicgis.validation.Rules;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping(value = "/api/basemap-keys/{provider}", headers = "X-Map-Client=local")
@Profile("postgis")
public class BasemapKeyController {
    private final BasemapKeyService service;

    BasemapKeyController(BasemapKeyService service) {
        this.service = service;
    }

    @ModelAttribute
    public void checkLocal(@PathVariable String provider, @RequestHeader("Host") String host) {
        if (!host.matches("(127\\.0\\.0\\.1|localhost)(:[0-9]+)?")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (!List.of("google", "amap", "baidu", "esri").contains(provider)) throw Rules.bad("未知底图");
    }

    @GetMapping
    public ResponseEntity<BasemapCredentials> load(@PathVariable String provider) {
        var result = service.load(provider);
        if (result.isEmpty()) return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result.get());
    }

    @PutMapping
    public void save(@PathVariable String provider, @RequestBody BasemapCredentials input) {
        service.save(provider, input);
    }

    @DeleteMapping
    public void delete(@PathVariable String provider) {
        service.delete(provider);
    }
}
