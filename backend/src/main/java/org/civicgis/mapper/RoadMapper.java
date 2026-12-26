package org.civicgis.mapper;

import java.util.List;
import java.util.Optional;
import org.civicgis.dto.RoadDetail;
import org.civicgis.entity.RoadLinkEntity;
import org.civicgis.validation.Rules;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.context.annotation.Profile;

@Mapper
@Profile("postgis")
public interface RoadMapper {
    Optional<RoadDetail> detail(@Param("id") long id);

    String viewport(@Param("extent") Rules.Bbox extent, @Param("after") Long after, @Param("limit") int limit);

    List<RoadLinkEntity> routingRoads(@Param("extent") Rules.Bbox extent);

    List<String> turnRules(@Param("extent") Rules.Bbox extent);

    List<RoadLinkEntity> matchingRoads(@Param("extent") Rules.Bbox extent);
}
