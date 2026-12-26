package org.civicgis.mapper;

import java.time.Instant;
import org.civicgis.validation.Rules.Bbox;
import org.civicgis.entity.RoadImportStats;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.context.annotation.Profile;

@Mapper
@Profile("postgis")
public interface RoadImportMapper {
    RoadImportStats upsertFeatures(@Param("category") String category, @Param("rows") String rows,
                                   @Param("timestamp") Instant timestamp);

    String features(@Param("category") String category, @Param("box") Bbox box);

    RoadImportStats upsert(@Param("rows") String rows, @Param("timestamp") Instant timestamp);
}
