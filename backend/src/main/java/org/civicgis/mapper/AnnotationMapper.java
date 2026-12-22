package org.civicgis.mapper;

import org.civicgis.dto.Annotation.Reference;
import org.civicgis.dto.Annotation.RangeInput;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.civicgis.dto.Annotation.Input;
import org.civicgis.dto.Annotation.Road;
import org.civicgis.entity.AnnotationEntity;
import org.springframework.context.annotation.Profile;

@Mapper
@Profile("postgis")
public interface AnnotationMapper {
    List<Reference> referencesForTrack(@Param("trackId") long trackId);
    Optional<AnnotationEntity> get(@Param("trackId") long trackId, @Param("pointNo") int pointNo);
    List<Road> roads(@Param("trackId") long trackId, @Param("pointNo") int pointNo);
    int save(@Param("trackId") long trackId, @Param("pointNo") int pointNo, @Param("input") Input input);
    int clearRoads(@Param("trackId") long trackId, @Param("pointNo") int pointNo);
    int linkRoads(@Param("trackId") long trackId, @Param("pointNo") int pointNo, @Param("ids") List<Long> ids);

    Optional<Integer> annotatedCount(@Param("trackId") long trackId, @Param("start") int start, @Param("end") int end);
    int insertRange(@Param("trackId") long trackId, @Param("start") int start, @Param("end") int end,
                    @Param("input") RangeInput input);
}
