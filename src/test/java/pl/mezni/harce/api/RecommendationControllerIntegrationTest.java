package pl.mezni.harce.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class RecommendationControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void metadataExposes607GamesAnd24Dimensions() throws Exception {
        mockMvc.perform(get("/api/metadata"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalGames").value(607))
                .andExpect(jsonPath("$.dimensions.length()").value(24));
    }

    @Test
    void getGameByIdReturnsSingleGame() throws Exception {
        mockMvc.perform(get("/api/games/GRA-PIASECKI1917-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("GRA-PIASECKI1917-001"))
                .andExpect(jsonPath("$.vector.length()").value(24));
    }

    @Test
    void similarReturnsRankedGamesForBothModels() throws Exception {
        mockMvc.perform(get("/api/recommend/similar/GRA-PIASECKI1917-001?model=cosine&limit=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("cosine"))
                .andExpect(jsonPath("$.items.length()").value(5));

        mockMvc.perform(get("/api/recommend/similar/GRA-PIASECKI1917-001?model=jaccard&limit=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("jaccard"))
                .andExpect(jsonPath("$.items.length()").value(5));
    }

    @Test
    void matchEndpointWorksForCosineWithHardFilter() throws Exception {
        String body = """
                {
                  "model": "cosine",
                  "limit": 5,
                  "desiredFeatures": {
                    "harcowka": 1.0,
                    "zmysly_umysl": 1.0,
                    "szybka_gra": 1.0,
                    "bez_sprzetu": 1.0
                  },
                  "minFilters": {
                    "harcowka": 0.7
                  }
                }
                """;

        mockMvc.perform(post("/api/recommend/match")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.items[0].matchPercent").isNumber());
    }

    @Test
    void invalidInputsReturnClean400() throws Exception {
        // Nieznane pole JSON (literowka minFilter zamiast minFilters)
        mockMvc.perform(post("/api/recommend/match")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"model\":\"cosine\",\"desiredFeatures\":{\"las\":1.0},\"minFilter\":{\"las\":0.6}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        // Float jako int dla limit
        mockMvc.perform(post("/api/recommend/match")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"model\":\"cosine\",\"limit\":2.7,\"desiredFeatures\":{\"las\":1.0}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        // Niepoprawny typ parametru limit
        mockMvc.perform(get("/api/recommend/similar/GRA-PIASECKI1917-001?limit=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid parameter value for: limit"));

        // Nieznany wymiar
        mockMvc.perform(post("/api/recommend/match")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"model\":\"cosine\",\"desiredFeatures\":{\"ksiezyc\":1.0}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void unknownGameReturns404() throws Exception {
        mockMvc.perform(get("/api/recommend/similar/NIE-ISTNIEJE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").exists());
    }
}
