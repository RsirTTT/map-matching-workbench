package org.civicgis.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class Annotation {
    private Annotation() {}

    public record Input(@NotNull String status, @NotNull @Size(max = 1) List<@NotNull @Positive Long> roadIds,
                        @NotNull @Size(max = 500) String note, @NotNull @PositiveOrZero Integer version) {}

    public record Road(long id, String name, OffsetDateTime snapshotAt, boolean changed) {}

    public record Result(int pointNo, String status, String note, int version, OffsetDateTime updatedAt,
                         List<Road> roads, Integer nextUnmarked) {}

    // 旧版多选、缺少快照或几何变化的点保留点号，等待人工复核。
    public record Reference(int pointNo, Long roadId) {}

    public record RangeInput(@NotNull @Positive Long roadId, @NotNull @Size(max = 500) String note) {}
    public record RangeResult(int total, int skipped, int inserted) {}
}
