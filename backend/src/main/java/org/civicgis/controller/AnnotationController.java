package org.civicgis.controller;

import org.civicgis.dto.Annotation.Reference;
import java.util.List;
import org.civicgis.dto.Annotation.RangeInput;
import org.civicgis.dto.Annotation.RangeResult;
import jakarta.validation.Valid;
import org.civicgis.dto.Annotation.Input;
import org.civicgis.dto.Annotation.Result;
import org.civicgis.service.AnnotationService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tracks/{trackId}/annotations")
@Profile("postgis")
public class AnnotationController {
    private final AnnotationService service;

    AnnotationController(AnnotationService service) {
        this.service = service;
    }

    @GetMapping("/references")
    public List<Reference> referencesForTrack(@PathVariable long trackId) {
        return service.referencesForTrack(trackId);
    }

    @GetMapping("/{pointNo}")
    public Result get(@PathVariable long trackId, @PathVariable int pointNo) {
        return service.get(trackId, pointNo);
    }

    @PutMapping("/{pointNo}")
    public Result save(@PathVariable long trackId, @PathVariable int pointNo, @Valid @RequestBody Input input) {
        return service.save(trackId, pointNo, input);
    }

    @GetMapping("/{pointNo}/range/{end}")
    public RangeResult preview(@PathVariable long trackId, @PathVariable int pointNo, @PathVariable int end) {
        return service.preview(trackId, pointNo, end);
    }

    @PutMapping("/{pointNo}/range/{end}")
    public RangeResult saveRange(@PathVariable long trackId, @PathVariable int pointNo, @PathVariable int end,
                                 @Valid @RequestBody RangeInput input) {
        return service.saveRange(trackId, pointNo, end, input);
    }
}
