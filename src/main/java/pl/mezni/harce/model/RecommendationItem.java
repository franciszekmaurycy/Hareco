package pl.mezni.harce.model;

import java.util.List;

public record RecommendationItem(
        Game game,
        double score,
        int matchPercent,
        List<String> matchedReasons
) {
    public RecommendationItem {
        matchedReasons = matchedReasons == null ? List.of() : List.copyOf(matchedReasons);
    }
}
