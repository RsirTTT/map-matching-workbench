package org.civicgis.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.civicgis.domain.RoadMatcher.Coordinate;
import tools.jackson.databind.JsonNode;

public final class RoadMatch {
    private RoadMatch() {}

    public record Sample(@NotNull Double lon, @NotNull Double lat) {}
    public record Window(@NotNull @Size(min = 1, max = 8) List<@Valid @NotNull Sample> points,
                  @Min(10) @Max(150) Integer radiusMeters,
                  @DecimalMin("0.01") @Max(500) Double sigmaMeters,
                  @DecimalMin("0.01") @Max(500) Double betaMeters) {}
    public record CandidateResult(long roadId, String roadName, Coordinate snapped, double offsetMeters,
                           double probability, boolean reachable, JsonNode geometry) {}
    public record SearchArea(Coordinate center, double radiusMeters) {}
    public record Result(Long roadId, String roadName, Coordinate snapped, Double offsetMeters, JsonNode geometry,
                  List<CandidateResult> candidates, int pointsUsed, SearchArea searchArea) {}
}
