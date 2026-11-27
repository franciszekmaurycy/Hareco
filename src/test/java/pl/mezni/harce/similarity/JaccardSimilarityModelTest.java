package pl.mezni.harce.similarity;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JaccardSimilarityModelTest {

    private final JaccardSimilarityModel model = new JaccardSimilarityModel();

    @Test
    void identicalSetsReturnOne() {
        double score = model.jaccard(Set.of("teren:las", "pora:noc"), Set.of("teren:las", "pora:noc"));
        assertEquals(1.0, score, 0.0001);
    }

    @Test
    void disjointSetsReturnZero() {
        double score = model.jaccard(Set.of("teren:las"), Set.of("teren:harcowka"));
        assertEquals(0.0, score, 0.0001);
    }

    @Test
    void partialOverlapCalculatesIntersectionOverUnion() {
        double score = model.jaccard(
                Set.of("teren:las", "pora:noc"),
                Set.of("teren:las", "pora:dzien")
        );
        assertEquals(1.0 / 3.0, score, 0.0001);
    }

    @Test
    void emptySetsReturnZero() {
        assertEquals(0.0, model.jaccard(Set.of(), Set.of("teren:las")));
        assertEquals(0.0, model.jaccard(Set.of(), Set.of()));
    }
}
