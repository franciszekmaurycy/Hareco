package pl.mezni.harce.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pl.mezni.harce.exception.GameNotFoundException;
import pl.mezni.harce.model.Game;
import pl.mezni.harce.model.MatchRequest;
import pl.mezni.harce.model.RecommendationResponse;
import pl.mezni.harce.repository.GameRepository;
import pl.mezni.harce.service.RecommendationService;

import java.util.Collection;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RecommendationController {

    private final GameRepository repository;
    private final RecommendationService recommendationService;

    public RecommendationController(GameRepository repository, RecommendationService recommendationService) {
        this.repository = repository;
        this.recommendationService = recommendationService;
    }

    @GetMapping("/games")
    public Collection<Game> getAllGames() {
        return repository.findAll();
    }

    @GetMapping("/games/{id}")
    public Game getGameById(@PathVariable String id) {
        return repository.findById(id)
                .orElseThrow(() -> new GameNotFoundException(id));
    }

    @GetMapping("/metadata")
    public Map<String, Object> getMetadata() {
        return Map.of(
                "totalGames", repository.count(),
                "dimensions", repository.getDimensions(),
                "tags", repository.getAllTags(),
                "models", List.of("cosine", "jaccard")
        );
    }

    @GetMapping("/recommend/similar/{id}")
    public RecommendationResponse recommendSimilar(
            @PathVariable String id,
            @RequestParam(defaultValue = "cosine") String model,
            @RequestParam(defaultValue = "6") int limit
    ) {
        return recommendationService.recommendSimilar(id, model, limit);
    }

    @PostMapping("/recommend/match")
    public RecommendationResponse recommendMatch(@RequestBody MatchRequest request) {
        return recommendationService.recommendMatch(request);
    }
}
