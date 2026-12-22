package org.civicgis.mapper;

import java.util.List;
import java.util.Optional;
import org.civicgis.entity.TrackEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.context.annotation.Profile;

@Mapper
@Profile("postgis")
public interface TrackMapper {
    TrackEntity save(@Param("name") String name, @Param("samples") String samples);

    List<TrackEntity> list(@Param("before") Long before, @Param("simulated") Boolean simulated);

    Optional<String> samples(@Param("id") long id);
}
