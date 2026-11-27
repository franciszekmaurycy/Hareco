package pl.mezni.harce.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import pl.mezni.harce.exception.GameNotFoundException;
import pl.mezni.harce.exception.InvalidRequestException;
import pl.mezni.harce.model.Game;
import pl.mezni.harce.model.MatchRequest;
import pl.mezni.harce.model.RecommendationItem;
import pl.mezni.harce.model.RecommendationResponse;
import pl.mezni.harce.repository.GameRepository;
import pl.mezni.harce.similarity.SimilarityModel;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RecommendationService {

    private static final int MAX_LIMIT = 50;
    private static final int MAX_FEATURES = 24;
    private static final int MAX_TAGS = 30;

    private final GameRepository repository;
    private final Map<String, SimilarityModel> modelsByName;
    private final Cache<String, CacheEntry> cache;

    private final Counter requestCounter;
    private final Counter cacheHitCounter;
    private final Counter cacheMissCounter;
    private final Timer computeTimer;

    public RecommendationService(
            GameRepository repository,
            List<SimilarityModel> models,
            MeterRegistry meterRegistry,
            @Value("${harce.cache-ttl-seconds:300}") long cacheTtlSeconds,
            @Value("${harce.cache-max-entries:500}") long cacheMaxEntries
    ) {
        this.repository = repository;
        this.modelsByName = models.stream()
                .collect(Collectors.toUnmodifiableMap(SimilarityModel::name, Function.identity()));
        this.cache = Caffeine.newBuilder()
                .maximumSize(cacheMaxEntries)
                .expireAfterWrite(Duration.ofSeconds(cacheTtlSeconds))
                .build();

        this.requestCounter = meterRegistry.counter("harce.reco.requests");
        this.cacheHitCounter = meterRegistry.counter("harce.reco.cache.hit");
        this.cacheMissCounter = meterRegistry.counter("harce.reco.cache.miss");
        this.computeTimer = meterRegistry.timer("harce.reco.compute");
    }

    public RecommendationResponse recommendSimilar(String gameId, String modelName, int limit) {
        requestCounter.increment();
        validateLimit(limit);
        SimilarityModel model = resolveModel(modelName);
        Game source = repository.findById(gameId)
                .orElseThrow(() -> new GameNotFoundException(gameId));

        String cacheKey = "similar:" + model.name() + ":" + source.id() + ":" + limit;
        CacheEntry cached = cache.getIfPresent(cacheKey);
        if (cached != null) {
            cacheHitCounter.increment();
            return new RecommendationResponse(model.name(), cached.totalCandidates(), true, cached.items());
        }

        cacheMissCounter.increment();
        List<String> dimensions = repository.getDimensions();

        List<RecommendationItem> items = computeTimer.record(() ->
                repository.findAll().stream()
                        .filter(candidate -> !candidate.id().equals(source.id()))
                        .map(candidate -> new ScoredGame(candidate, model.scoreSimilar(source, candidate)))
                        .filter(scored -> scored.score() > 0.0)
                        .sorted(Comparator.comparingDouble(ScoredGame::score).reversed()
                                .thenComparing(scored -> scored.game().id()))
                        .limit(limit)
                        .map(scored -> toItem(
                                scored.game(),
                                scored.score(),
                                model.explainSimilar(source, scored.game(), dimensions)
                        ))
                        .toList()
        );

        int totalCandidates = Math.max(0, repository.count() - 1);
        cache.put(cacheKey, new CacheEntry(items, totalCandidates));
        return new RecommendationResponse(model.name(), totalCandidates, false, items);
    }

    public RecommendationResponse recommendMatch(MatchRequest request) {
        requestCounter.increment();
        if (request == null) {
            throw new InvalidRequestException("Request body is required");
        }
        validateLimit(request.limit());
        SimilarityModel model = resolveModel(request.model());
        validateFeatureMap("desiredFeatures", request.desiredFeatures());
        validateFeatureMap("minFilters", request.minFilters());
        validateTags(request.desiredTags());
        model.validateMatch(request);

        String cacheKey = buildMatchCacheKey(model.name(), request);
        CacheEntry cached = cache.getIfPresent(cacheKey);
        if (cached != null) {
            cacheHitCounter.increment();
            return new RecommendationResponse(model.name(), cached.totalCandidates(), true, cached.items());
        }

        cacheMissCounter.increment();
        List<String> dimensions = repository.getDimensions();

        List<Game> filteredCandidates = repository.findAll().stream()
                .filter(game -> passesMinFilters(game, request.minFilters()))
                .toList();

        List<RecommendationItem> items = computeTimer.record(() ->
                filteredCandidates.stream()
                        .map(candidate -> new ScoredGame(candidate, model.scoreMatch(request, candidate, dimensions)))
                        .filter(scored -> scored.score() > 0.0)
                        .sorted(Comparator.comparingDouble(ScoredGame::score).reversed()
                                .thenComparing(scored -> scored.game().id()))
                        .limit(request.limit())
                        .map(scored -> toItem(
                                scored.game(),
                                scored.score(),
                                model.explainMatch(request, scored.game())
                        ))
                        .toList()
        );

        cache.put(cacheKey, new CacheEntry(items, filteredCandidates.size()));
        return new RecommendationResponse(model.name(), filteredCandidates.size(), false, items);
    }

    private void validateFeatureMap(String fieldName, Map<String, Double> map) {
        if (map.size() > MAX_FEATURES) {
            throw new InvalidRequestException(fieldName + " accepts at most " + MAX_FEATURES + " dimensions");
        }
        Set<String> validDims = repository.getDimensionSet();
        for (Map.Entry<String, Double> entry : map.entrySet()) {
            String key = entry.getKey();
            Double val = entry.getValue();
            if (!validDims.contains(key)) {
                throw new InvalidRequestException("Unknown dimension in " + fieldName + ": " + key);
            }
            if (val == null || !Double.isFinite(val) || val < 0.0 || val > 1.0) {
                throw new InvalidRequestException("Value for '" + key + "' in " + fieldName + " must be in [0.0, 1.0]");
            }
        }
    }

    private void validateTags(Set<String> tags) {
        if (tags.size() > MAX_TAGS) {
            throw new InvalidRequestException("desiredTags accepts at most " + MAX_TAGS + " tags");
        }
        Set<String> validTags = repository.getAllTags();
        for (String tag : tags) {
            if (!validTags.contains(tag)) {
                throw new InvalidRequestException("Unknown tag in desiredTags: " + tag);
            }
        }
    }

    private boolean passesMinFilters(Game game, Map<String, Double> minFilters) {
        for (Map.Entry<String, Double> filter : minFilters.entrySet()) {
            double gameValue = game.features().getOrDefault(filter.getKey(), 0.0);
            if (gameValue < filter.getValue()) {
                return false;
            }
        }
        return true;
    }

    private RecommendationItem toItem(Game game, double rawScore, List<String> reasons) {
        double roundedScore = Math.round(rawScore * 10000.0) / 10000.0;
        int matchPercent = (int) Math.round(rawScore * 100.0);
        return new RecommendationItem(game, roundedScore, matchPercent, reasons);
    }

    private SimilarityModel resolveModel(String modelName) {
        String key = (modelName == null || modelName.isBlank()) ? "cosine" : modelName.trim().toLowerCase(Locale.ROOT);
        SimilarityModel model = modelsByName.get(key);
        if (model == null) {
            throw new InvalidRequestException("Unsupported model: " + modelName + ". Available: " + modelsByName.keySet());
        }
        return model;
    }

    private void validateLimit(int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new InvalidRequestException("Limit must be between 1 and " + MAX_LIMIT);
        }
    }

    private String buildMatchCacheKey(String modelName, MatchRequest request) {
        return "match:" + modelName
                + ":" + request.limit()
                + ":" + new TreeMap<>(request.desiredFeatures())
                + ":" + new TreeSet<>(request.desiredTags())
                + ":" + new TreeMap<>(request.minFilters());
    }

    private record ScoredGame(Game game, double score) {
    }

    private record CacheEntry(List<RecommendationItem> items, int totalCandidates) {
    }
}
