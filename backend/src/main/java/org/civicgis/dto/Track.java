package org.civicgis.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class Track {
    private Track() {}

    public record Sample(@NotNull Double lon, @NotNull Double lat, @NotNull Boolean breakBefore,
                  @Size(max = 64) String timestamp) {}
    public record Upload(@NotBlank @Size(max = 255) String name,
                  @NotNull @Size(min = 1, max = 20000) List<@NotNull @Valid Sample> samples) {}
    public record Summary(long id, String name, int pointCount, OffsetDateTime importedAt, String simulationKey) {}
}
