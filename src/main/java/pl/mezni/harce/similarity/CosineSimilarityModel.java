package pl.mezni.harce.similarity;

import org.springframework.stereotype.Component;
import pl.mezni.harce.exception.InvalidRequestException;
import pl.mezni.harce.model.Game;
import pl.mezni.harce.model.MatchRequest;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Component
public class CosineSimilarityModel implements SimilarityModel {

    @Override
    public String name() {
        return "cosine";
    }

    @Override
    public void validateMatch(MatchRequest request) {
        if (request.desiredFeatures().isEmpty()) {
            throw new InvalidRequestException("Cosine match requires at least one feature in desiredFeatures");
        }
    }

    @Override
    public double scoreSimilar(Game source, Game candidate) {
        return cosine(source.vector(), candidate.vector());
    }

    @Override
    public double scoreMatch(MatchRequest request, Game candidate, List<String> dimensions) {
        List<Double> candidateVec = candidate.vector();
        if (dimensions.size() != candidateVec.size()) {
            throw new IllegalStateException("Vector size mismatch for game: " + candidate.id());
        }

        double dotProduct = 0.0;
        double normQuery = 0.0;
        double normCandidate = 0.0;

        for (int i = 0; i < dimensions.size(); i++) {
            double q = request.desiredFeatures().getOrDefault(dimensions.get(i), 0.0);
            double c = candidateVec.get(i);
            dotProduct += q * c;
            normQuery += q * q;
            normCandidate += c * c;
        }

        return finalizeCosine(dotProduct, normQuery, normCandidate);
    }

    @Override
    public List<String> explainSimilar(Game source, Game candidate, List<String> dimensions) {
        return dimensions.stream()
                .map(dim -> Map.entry(
                        dim,
                        source.features().getOrDefault(dim, 0.0) * candidate.features().getOrDefault(dim, 0.0)
                ))
                .filter(entry -> entry.getValue() >= 0.36)
                .sorted(Map.Entry.<String, Double>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(4)
                .map(entry -> entry.getKey() + " (" + Math.round(candidate.features().getOrDefault(entry.getKey(), 0.0) * 100) + "%)")
                .toList();
    }

    @Override
    public List<String> explainMatch(MatchRequest request, Game candidate) {
        return request.desiredFeatures().entrySet().stream()
                .filter(entry -> entry.getValue() > 0.0)
                .map(entry -> Map.entry(
                        entry.getKey(),
                        entry.getValue() * candidate.features().getOrDefault(entry.getKey(), 0.0)
                ))
                .filter(entry -> entry.getValue() > 0.0)
                .sorted(Map.Entry.<String, Double>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(4)
                .map(entry -> entry.getKey() + " (" + Math.round(candidate.features().getOrDefault(entry.getKey(), 0.0) * 100) + "%)")
                .toList();
    }

    public double cosine(List<Double> a, List<Double> b) {
        if (a.size() != b.size()) {
            throw new IllegalArgumentException("Vectors must have the same length: " + a.size() + " vs " + b.size());
        }
        if (a.isEmpty()) {
            return 0.0;
        }

        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;

        for (int i = 0; i < a.size(); i++) {
            double va = a.get(i);
            double vb = b.get(i);
            if (!Double.isFinite(va) || !Double.isFinite(vb)) {
                return 0.0;
            }
            dotProduct += va * vb;
            normA += va * va;
            normB += vb * vb;
        }

        return finalizeCosine(dotProduct, normA, normB);
    }

    private double finalizeCosine(double dotProduct, double normA, double normB) {
        if (normA == 0.0 || normB == 0.0 || !Double.isFinite(dotProduct)) {
            return 0.0;
        }
        double raw = dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
        if (!Double.isFinite(raw)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, raw));
    }
}
