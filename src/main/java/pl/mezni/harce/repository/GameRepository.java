package pl.mezni.harce.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import pl.mezni.harce.model.Game;
import pl.mezni.harce.model.GameCatalog;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

@Repository
public class GameRepository {

    private final List<String> dimensions;
    private final Set<String> dimensionSet;
    private final Map<String, Game> gamesById;
    private final Set<String> allTags;

    public GameRepository(
            ObjectMapper objectMapper,
            @Value("${harce.catalog-path}") String catalogPath
    ) throws IOException {
        Path path = Path.of(catalogPath);
        if (!Files.exists(path)) {
            throw new IllegalStateException("Catalog file not found: " + path.toAbsolutePath());
        }

        GameCatalog catalog = objectMapper.readValue(Files.readString(path), GameCatalog.class);
        if (catalog.dimensions().isEmpty()) {
            throw new IllegalStateException("Catalog dimensions list is empty");
        }

        int expectedSize = catalog.dimensions().size();
        Map<String, Game> loaded = new LinkedHashMap<>();
        Set<String> tagCollector = new TreeSet<>();

        for (Game game : catalog.games()) {
            validateGame(game, expectedSize);
            if (loaded.putIfAbsent(game.id(), game) != null) {
                throw new IllegalStateException("Duplicate game id in catalog: " + game.id());
            }
            tagCollector.addAll(game.tags());
        }

        this.dimensions = List.copyOf(catalog.dimensions());
        this.dimensionSet = Set.copyOf(this.dimensions);
        this.gamesById = Collections.unmodifiableMap(loaded);
        this.allTags = Collections.unmodifiableSet(tagCollector);
    }

    private void validateGame(Game game, int expectedVectorSize) {
        if (game.id() == null || game.id().isBlank()) {
            throw new IllegalStateException("Game with blank id found in catalog");
        }
        if (game.vector().size() != expectedVectorSize) {
            throw new IllegalStateException("Invalid vector size for game " + game.id()
                    + ": expected " + expectedVectorSize + ", got " + game.vector().size());
        }
        for (Double val : game.vector()) {
            if (val == null || !Double.isFinite(val) || val < 0.0 || val > 1.0) {
                throw new IllegalStateException("Out-of-range vector value in game " + game.id() + ": " + val);
            }
        }
        if (game.tags().isEmpty()) {
            throw new IllegalStateException("Game has empty tags: " + game.id());
        }
    }

    public Collection<Game> findAll() {
        return gamesById.values();
    }

    public Optional<Game> findById(String id) {
        return Optional.ofNullable(gamesById.get(id));
    }

    public List<String> getDimensions() {
        return dimensions;
    }

    public Set<String> getDimensionSet() {
        return dimensionSet;
    }

    public Set<String> getAllTags() {
        return allTags;
    }

    public int count() {
        return gamesById.size();
    }
}
