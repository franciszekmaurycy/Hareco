package pl.mezni.harce.model;

import java.util.List;

public record GameCatalog(
        String schemaVersion,
        String model,
        List<String> dimensions,
        List<Game> games
) {
    public GameCatalog {
        dimensions = dimensions == null ? List.of() : List.copyOf(dimensions);
        games = games == null ? List.of() : List.copyOf(games);
    }
}
