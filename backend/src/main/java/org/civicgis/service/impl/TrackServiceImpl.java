package org.civicgis.service.impl;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.civicgis.dto.Track.Sample;
import org.civicgis.dto.Track.Summary;
import org.civicgis.dto.Track.Upload;
import org.civicgis.entity.TrackEntity;
import org.civicgis.mapper.TrackMapper;
import org.civicgis.service.TrackService;
import org.civicgis.validation.Rules;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
@Profile("postgis")
public class TrackServiceImpl implements TrackService {
    private final TrackMapper mapper;
    private final JsonMapper json;

    TrackServiceImpl(TrackMapper mapper, JsonMapper json) {
        this.json = json;
        this.mapper = mapper;
    }

    @Override
    public Summary save(Upload input) {
        for (Sample sample : input.samples()) {
            Rules.point(sample.lon(), sample.lat());
            if (sample.timestamp() != null) {
                try {
                    OffsetDateTime.parse(sample.timestamp());
                } catch (DateTimeParseException e) {
                    throw Rules.bad("时间须为带时区的 ISO 8601 格式");
                }
            }
        }
        return summary(mapper.save(input.name(), json.writeValueAsString(input.samples())));
    }

    @Override
    public List<Summary> list(Long before, Boolean simulated) {
        Rules.cursor(before);
        return mapper.list(before, simulated).stream().map(this::summary).toList();
    }

    @Override
    public String samples(long id) {
        Rules.cursor(id);
        return mapper.samples(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到轨迹"));
    }

    private Summary summary(TrackEntity row) {
        return new Summary(row.id(), row.name(), row.pointCount(), row.importedAt(), row.simulationKey());
    }
}
