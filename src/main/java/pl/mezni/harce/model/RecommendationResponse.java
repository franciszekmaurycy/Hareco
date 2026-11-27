package pl.mezni.harce.model;

import java.util.List;

public record RecommendationResponse(
        String model,
        int totalCandidates,
        boolean cacheHit,
        List<RecommendationItem> items
) {
    public RecommendationResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
