package pl.mezni.harce.service;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pl.mezni.harce.exception.GameNotFoundException;
import pl.mezni.harce.exception.InvalidRequestException;
import pl.mezni.harce.model.Game;
import pl.mezni.harce.model.MatchRequest;
import pl.mezni.harce.model.RecommendationResponse;
import pl.mezni.harce.repository.GameRepository;
import pl.mezni.harce.similarity.CosineSimilarityModel;
import pl.mezni.harce.similarity.JaccardSimilarityModel;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    @Mock
    private GameRepository repository;

    private RecommendationService service;

    private final List<String> dims = List.of("las", "harcowka", "zwiad_tropienie");
    private final Set<String> dimSet = Set.of("las", "harcowka", "zwiad_tropienie");
    private final Set<String> allTags = Set.of("teren:las", "teren:harcowka", "styl:zwiad_podchody", "styl:zmysly_pamiec");

    private final Game forestGame = new Game(
            "G-FOREST", "Podchody w lesie", "Gra terenowa", "Jasinski", "Harce", 1945, 10, "a.png", "Harce",
            List.of(), Map.of("las", 1.0, "harcowka", 0.0, "zwiad_tropienie", 1.0),
            List.of(1.0, 0.0, 1.0), Set.of("teren:las", "styl:zwiad_podchody")
    );

    private final Game indoorGame = new Game(
            "G-INDOOR", "Odrysuj sciane", "Gra w izbie", "Dabrowski", "Izba", 1934, 15, "b.png", "Izba",
            List.of(), Map.of("las", 0.0, "harcowka", 1.0, "zwiad_tropienie", 0.0),
            List.of(0.0, 1.0, 0.0), Set.of("teren:harcowka", "styl:zmysly_pamiec")
    );

    private final Game hybridGame = new Game(
            "G-HYBRID", "Zwiad przy sali", "Gra mieszana", "Mojmir", "Skaut", 1918, 20, "c.png", "Harce",
            List.of(), Map.of("las", 0.7, "harcowka", 0.7, "zwiad_tropienie", 0.8),
            List.of(0.7, 0.7, 0.8), Set.of("teren:las", "teren:harcowka", "styl:zwiad_podchody")
    );

    @BeforeEach
    void setUp() {
        lenient().when(repository.getDimensions()).thenReturn(dims);
        lenient().when(repository.getDimensionSet()).thenReturn(dimSet);
        lenient().when(repository.getAllTags()).thenReturn(allTags);

        service = new RecommendationService(
                repository,
                List.of(new CosineSimilarityModel(), new JaccardSimilarityModel()),
                new SimpleMeterRegistry(),
                300,
                100
        );
    }

    @Test
    void recommendSimilarExcludesSourceAndUsesCacheOnSecondCall() {
        when(repository.findById("G-FOREST")).thenReturn(Optional.of(forestGame));
        when(repository.findAll()).thenReturn(List.of(forestGame, indoorGame, hybridGame));
        when(repository.count()).thenReturn(3);

        RecommendationResponse first = service.recommendSimilar("G-FOREST", "cosine", 5);
        RecommendationResponse second = service.recommendSimilar("G-FOREST", "cosine", 5);

        assertFalse(first.cacheHit());
        assertTrue(second.cacheHit());
        assertEquals(1, first.items().size());
        assertEquals("G-HYBRID", first.items().getFirst().game().id());
        verify(repository, times(1)).findAll();
    }

    @Test
    void recommendSimilarSupportsJaccardModel() {
        when(repository.findById("G-FOREST")).thenReturn(Optional.of(forestGame));
        when(repository.findAll()).thenReturn(List.of(forestGame, indoorGame, hybridGame));
        when(repository.count()).thenReturn(3);

        RecommendationResponse response = service.recommendSimilar("G-FOREST", "jaccard", 5);

        assertEquals("jaccard", response.model());
        assertEquals(1, response.items().size());
        assertEquals("G-HYBRID", response.items().getFirst().game().id());
    }

    @Test
    void recommendMatchAppliesHardMinFiltersBeforeCosineScoring() {
        when(repository.findAll()).thenReturn(List.of(forestGame, indoorGame, hybridGame));

        MatchRequest request = new MatchRequest(
                "cosine",
                5,
                Map.of("zwiad_tropienie", 1.0, "las", 0.5),
                Set.of(),
                Map.of("harcowka", 0.6)
        );

        RecommendationResponse response = service.recommendMatch(request);

        assertEquals(2, response.totalCandidates());
        assertEquals(1, response.items().size());
        assertEquals("G-HYBRID", response.items().getFirst().game().id());
    }

    @Test
    void recommendMatchSupportsJaccardOnTags() {
        when(repository.findAll()).thenReturn(List.of(forestGame, indoorGame, hybridGame));

        MatchRequest request = new MatchRequest(
                "jaccard",
                5,
                Map.of(),
                Set.of("teren:las", "styl:zwiad_podchody"),
                Map.of()
        );

        RecommendationResponse response = service.recommendMatch(request);

        assertEquals("jaccard", response.model());
        assertEquals("G-FOREST", response.items().get(0).game().id());
        assertEquals(100, response.items().get(0).matchPercent());
        assertEquals("G-HYBRID", response.items().get(1).game().id());
    }

    @Test
    void recommendMatchRejectsUnknownDimensionOrTagOrOutOfRangeValues() {
        MatchRequest unknownDim = new MatchRequest("cosine", 5, Map.of("nieznany_wymiar", 1.0), Set.of(), Map.of());
        MatchRequest negativeVal = new MatchRequest("cosine", 5, Map.of("las", -0.5), Set.of(), Map.of());
        MatchRequest tooHighVal = new MatchRequest("cosine", 5, Map.of("las", 1.5), Set.of(), Map.of());
        MatchRequest nanFilter = new MatchRequest("cosine", 5, Map.of("las", 1.0), Set.of(), Map.of("las", Double.NaN));
        MatchRequest unknownTag = new MatchRequest("jaccard", 5, Map.of(), Set.of("teren:mars"), Map.of());

        assertThrows(InvalidRequestException.class, () -> service.recommendMatch(unknownDim));
        assertThrows(InvalidRequestException.class, () -> service.recommendMatch(negativeVal));
        assertThrows(InvalidRequestException.class, () -> service.recommendMatch(tooHighVal));
        assertThrows(InvalidRequestException.class, () -> service.recommendMatch(nanFilter));
        assertThrows(InvalidRequestException.class, () -> service.recommendMatch(unknownTag));
    }

    @Test
    void recommendSimilarThrowsWhenGameNotFound() {
        when(repository.findById("MISSING")).thenReturn(Optional.empty());

        assertThrows(GameNotFoundException.class,
                () -> service.recommendSimilar("MISSING", "cosine", 5));
    }

    @Test
    void throwsOnUnsupportedModel() {
        assertThrows(InvalidRequestException.class,
                () -> service.recommendSimilar("G-FOREST", "euclidean", 5));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -5, 51})
    void throwsOnInvalidLimit(int badLimit) {
        assertThrows(InvalidRequestException.class,
                () -> service.recommendSimilar("G-FOREST", "cosine", badLimit));
    }
}
