package org.civicgis.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.civicgis.dto.Track.Summary;
import org.civicgis.dto.Track.Upload;
import org.civicgis.service.TrackService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tracks")
@Profile("postgis")
public class TrackController {
    private final TrackService service;

    TrackController(TrackService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Summary save(@Valid @RequestBody Upload input) {
        return service.save(input);
    }

    @GetMapping
    public List<Summary> list(@RequestParam(required = false) Long before,
                              @RequestParam(required = false) Boolean simulated) {
        return service.list(before, simulated);
    }

    @GetMapping(value = "/{id}", produces = "application/json")
    public String samples(@PathVariable long id) {
        return service.samples(id);
    }
}
