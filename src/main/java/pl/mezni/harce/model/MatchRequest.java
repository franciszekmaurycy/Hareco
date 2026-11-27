package pl.mezni.harce.model;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

public record MatchRequest(
        String model,
        Integer limit,
        Map<String, Double> desiredFeatures,
        Set<String> desiredTags,
        Map<String, Double> minFilters
) {
    public MatchRequest {
        model = (model == null || model.isBlank()) ? "cosine" : model.trim().toLowerCase(Locale.ROOT);
        limit = (limit == null) ? 12 : limit;
        desiredFeatures = desiredFeatures == null ? Map.of() : Map.copyOf(desiredFeatures);
        desiredTags = desiredTags == null ? Set.of() : Set.copyOf(desiredTags);
        minFilters = minFilters == null ? Map.of() : Map.copyOf(minFilters);
    }
}
