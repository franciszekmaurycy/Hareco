package pl.mezni.harce.similarity;

import org.junit.jupiter.api.Test;
import pl.mezni.harce.model.Game;
import pl.mezni.harce.model.MatchRequest;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CosineSimilarityModelTest {

    private final CosineSimilarityModel model = new CosineSimilarityModel();

    @Test
    void identicalVectorsReturnExactlyOneWithoutFloatingPointOverflow() {
        double score = model.cosine(List.of(0.3, 0.7, 0.9, 0.1), List.of(0.3, 0.7, 0.9, 0.1));
        assertEquals(1.0, score, 0.0001);
        assertTrue(score <= 1.0);
    }

    @Test
    void orthogonalVectorsReturnZero() {
        double score = model.cosine(List.of(1.0, 0.0), List.of(0.0, 1.0));
        assertEquals(0.0, score, 0.0001);
    }

    @Test
    void zeroEmptyAndNonFiniteVectorsReturnZero() {
        assertEquals(0.0, model.cosine(List.of(0.0, 0.0), List.of(1.0, 1.0)));
        assertEquals(0.0, model.cosine(List.of(), List.of()));
        assertEquals(0.0, model.cosine(List.of(Double.NaN, 1.0), List.of(1.0, 1.0)));
    }

    @Test
    void mismatchedVectorLengthsThrowException() {
        assertThrows(IllegalArgumentException.class,
                () -> model.cosine(List.of(1.0), List.of(1.0, 1.0)));
    }

    @Test
    void matchScoresDesiredFeaturesAndExplainsDeterministically() {
        List<String> dims = List.of("las", "harcowka", "noc");
        Game forestNightGame = new Game(
                "G1", "Podchody", "Opis", "Autor", "Ksiazka", 1945, 1, "g1.png", "Harce",
                List.of(), Map.of("las", 1.0, "harcowka", 0.0, "noc", 1.0),
                List.of(1.0, 0.0, 1.0), Set.of("teren:las", "pora:noc")
        );

        MatchRequest request = new MatchRequest(
                "cosine", 5, Map.of("las", 1.0, "noc", 1.0), Set.of(), Map.of()
        );

        assertEquals(1.0, model.scoreMatch(request, forestNightGame, dims), 0.0001);
        List<String> reasons = model.explainMatch(request, forestNightGame);
        assertEquals(List.of("las (100%)", "noc (100%)"), reasons);
    }
}
