package pl.mezni.harce.similarity;

import org.springframework.stereotype.Component;
import pl.mezni.harce.exception.InvalidRequestException;
import pl.mezni.harce.model.Game;
import pl.mezni.harce.model.MatchRequest;

import java.util.List;
import java.util.Set;

@Component
public class JaccardSimilarityModel implements SimilarityModel {

    @Override
    public String name() {
        return "jaccard";
    }

    @Override
    public void validateMatch(MatchRequest request) {
        if (request.desiredTags().isEmpty()) {
            throw new InvalidRequestException("Jaccard match requires at least one tag in desiredTags");
        }
    }

    @Override
    public double scoreSimilar(Game source, Game candidate) {
        return jaccard(source.tags(), candidate.tags());
    }

    @Override
    public double scoreMatch(MatchRequest request, Game candidate, List<String> dimensions) {
        return jaccard(request.desiredTags(), candidate.tags());
    }

    @Override
    public List<String> explainSimilar(Game source, Game candidate, List<String> dimensions) {
        return sharedTags(source.tags(), candidate.tags());
    }

    @Override
    public List<String> explainMatch(MatchRequest request, Game candidate) {
        return sharedTags(request.desiredTags(), candidate.tags());
    }

    public double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }

        Set<String> smaller = a.size() <= b.size() ? a : b;
        Set<String> larger = a.size() <= b.size() ? b : a;

        int intersection = 0;
        for (String tag : smaller) {
            if (larger.contains(tag)) {
                intersection++;
            }
        }

        int union = a.size() + b.size() - intersection;
        return (double) intersection / union;
    }

    private List<String> sharedTags(Set<String> a, Set<String> b) {
        return a.stream()
                .filter(b::contains)
                .sorted()
                .limit(4)
                .toList();
    }
}
