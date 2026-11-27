package pl.mezni.harce.similarity;

import pl.mezni.harce.model.Game;
import pl.mezni.harce.model.MatchRequest;

import java.util.List;

public interface SimilarityModel {

    String name();

    void validateMatch(MatchRequest request);

    double scoreSimilar(Game source, Game candidate);

    double scoreMatch(MatchRequest request, Game candidate, List<String> dimensions);

    List<String> explainSimilar(Game source, Game candidate, List<String> dimensions);

    List<String> explainMatch(MatchRequest request, Game candidate);
}
