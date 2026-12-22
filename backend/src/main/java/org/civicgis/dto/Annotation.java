package org.civicgis.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class Annotation {
    private Annotation() {}

    public record Input(@NotNull String status, @NotNull @Size(max = 8) List<@NotNull @Positive Long> roadIds,
                        @NotNull @Size(max = 500) String note, @NotNull @PositiveOrZero Integer version) {}

    public record Road(long id, String name, OffsetDateTime snapshotAt, boolean changed) {}

    public record Result(int pointNo, String status, String note, int version, OffsetDateTime updatedAt,
                         List<Road> roads, Integer nextUnmarked) {}

    public record RangeInput(@NotNull @Positive Long roadId, @NotNull @Size(max = 500) String note) {}
    public record RangeResult(int total, int skipped, int inserted) {}
}
