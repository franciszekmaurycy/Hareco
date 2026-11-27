package pl.mezni.harce.model;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record Game(
        String id,
        String title,
        String summary,
        String sourceAuthor,
        String sourceTitle,
        Integer sourceYear,
        Integer sourcePage,
        String scanFile,
        String category,
        List<String> equipment,
        Map<String, Double> features,
        List<Double> vector,
        Set<String> tags
) {
    public Game {
        equipment = equipment == null ? List.of() : List.copyOf(equipment);
        features = features == null ? Map.of() : Map.copyOf(features);
        vector = vector == null ? List.of() : List.copyOf(vector);
        tags = tags == null ? Set.of() : Set.copyOf(tags);
    }
}
