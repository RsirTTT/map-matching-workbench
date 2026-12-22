package org.civicgis.service.impl;

import org.civicgis.dto.Annotation.Reference;
import org.civicgis.dto.Annotation.RangeInput;
import org.civicgis.dto.Annotation.RangeResult;
import java.util.List;
import java.util.Set;
import org.civicgis.dto.Annotation.Input;
import org.civicgis.dto.Annotation.Road;
import org.civicgis.dto.Annotation.Result;
import org.civicgis.entity.AnnotationEntity;
import org.civicgis.mapper.AnnotationMapper;
import org.civicgis.service.AnnotationService;
import org.civicgis.validation.Rules;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("postgis")
public class AnnotationServiceImpl implements AnnotationService {
    private final AnnotationMapper mapper;

    AnnotationServiceImpl(AnnotationMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Reference> referencesForTrack(long trackId) {
        find(trackId, 1);
        return mapper.referencesForTrack(trackId);
    }

    private AnnotationEntity find(long trackId, int pointNo) {
        return mapper.get(trackId, pointNo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "轨迹或采样点不存在"));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Result get(long trackId, int pointNo) {
        var row = find(trackId, pointNo);
        List<Road> roads = "confirmed".equals(row.status()) ? mapper.roads(trackId, pointNo) : List.of();
        return new Result(pointNo, row.status(), row.note(), row.version(), row.updatedAt(), roads, row.nextUnmarked());
    }

    @Override
    @Transactional
    public Result save(long trackId, int pointNo, Input input) {
        var ids = input.roadIds();
        if (!Set.of("confirmed", "uncertain", "missing").contains(input.status())
                || ids.size() != ("confirmed".equals(input.status()) ? 1 : 0)) {
            throw Rules.bad("确认路段时必须选择一条道路，其他状态不能绑定道路");
        }
        find(trackId, pointNo);
        if (mapper.save(trackId, pointNo, input) != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该点已被修改，请重新加载后再标注");
        }
        mapper.clearRoads(trackId, pointNo);
        if (!ids.isEmpty() && mapper.linkRoads(trackId, pointNo, ids) != ids.size()) {
            throw Rules.bad("所选路段不存在，请刷新路网");
        }
        return get(trackId, pointNo);
    }

    @Override
    public RangeResult preview(long trackId, int start, int end) {
        if (start < 1 || end < start || end - start >= 500) {
            throw Rules.bad("起止点无效或超过 500 点");
        }
        int skipped = mapper.annotatedCount(trackId, start, end)
                .orElseThrow(() -> Rules.bad("轨迹不存在、终点越界或区间跨越了轨迹断点"));
        return new RangeResult(end - start + 1, skipped, 0);
    }

    @Override
    @Transactional
    public RangeResult saveRange(long trackId, int start, int end, RangeInput input) {
        int total = preview(trackId, start, end).total();
        // 以数据库最终写入的行数为准，预览后其他人保存的点也会被跳过。
        int inserted = mapper.insertRange(trackId, start, end, input);
        if (inserted < 0) throw Rules.bad("所选路段不存在，请刷新路网");
        return new RangeResult(total, total - inserted, inserted);
    }
}
