package org.civicgis.service;

import org.civicgis.dto.Annotation.Reference;
import java.util.List;
import org.civicgis.dto.Annotation.RangeInput;
import org.civicgis.dto.Annotation.RangeResult;
import org.civicgis.dto.Annotation.Input;
import org.civicgis.dto.Annotation.Result;

public interface AnnotationService {
    List<Reference> referencesForTrack(long trackId);
    Result get(long trackId, int pointNo);
    Result save(long trackId, int pointNo, Input input);

    RangeResult preview(long trackId, int start, int end);
    RangeResult saveRange(long trackId, int start, int end, RangeInput input);
}
