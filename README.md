# Hareco — Scouting Game Recommendation Microservice

Minimalist, explainable recommendation microservice built in **Java 21 + Spring Boot 3.4** serving **607 historical Polish scouting games (1917–1945)** for troop leaders on **[scouting4men.pl/harce](https://scouting4men.pl/harce/)**.

> **Live Demo:** [scouting4men.pl/harce](https://scouting4men.pl/harce/) *(Polish UI for scout leaders — an interactive auto-demo starts after 3 seconds)*
> **Origin:** Production evolution of the recommendation architecture originally prototyped in [`liB`](https://github.com/franciszekmaurycy/liB).

---

## Architecture (Offline → Online)

```text
8 Historical Scouting Manuals (607 games)
        │
        ▼  offline/vectorize_games.py + offline/analyze_batch.py (Python)
Calibrated 24D feature vectors [0.0–1.0] + closed-vocabulary tags
        │
        ▼  immutable snapshot
data/games_catalog.json
        │
        ▼  loaded once at startup (GameRepository)
Hareco Spring Boot 3.4 Microservice (Java 21)
  ├── Strict JSON & domain validation (400 / 404 via @RestControllerAdvice)
  ├── Bounded Caffeine TTL Cache (max 500 entries, 5-min TTL)
  ├── Hard pre-filtering (minFilters, e.g. indoor >= 0.7 for rain)
  ├── Strategy Pattern (Cosine 24D vector / Jaccard tag set)
  ├── Deterministic top-K ranking + lazy explainability (matchedReasons)
  └── Micrometer + Prometheus metrics (/actuator/prometheus)
```

---

## Codebase Map (For Quick Code Review)

| File | Responsibility |
| --- | --- |
| [`RecommendationController.java`](src/main/java/pl/mezni/harce/api/RecommendationController.java) | REST endpoints (`/api/metadata`, `/api/games`, `/api/recommend/similar/{id}`, `/api/recommend/match`) |
| [`ApiExceptionHandler.java`](src/main/java/pl/mezni/harce/api/ApiExceptionHandler.java) | Centralized HTTP `400` / `404` mapping for domain exceptions, bad types, and unknown JSON fields |
| [`RecommendationService.java`](src/main/java/pl/mezni/harce/service/RecommendationService.java) | Validation, Caffeine TTL cache, pre-filtering, Stream scoring, deterministic tie-breaking, Micrometer counters/timers |
| [`SimilarityModel.java`](src/main/java/pl/mezni/harce/similarity/SimilarityModel.java) | Strategy interface injected as `List<SimilarityModel>` via Spring DI |
| [`CosineSimilarityModel.java`](src/main/java/pl/mezni/harce/similarity/CosineSimilarityModel.java) | L2 cosine similarity on 24D continuous vectors + top contributing dimensions |
| [`JaccardSimilarityModel.java`](src/main/java/pl/mezni/harce/similarity/JaccardSimilarityModel.java) | Set-based `|A ∩ B| / |A ∪ B|` similarity on closed-vocabulary tags |
| [`GameRepository.java`](src/main/java/pl/mezni/harce/repository/GameRepository.java) | Startup snapshot loader into immutable collections |
| [`model/`](src/main/java/pl/mezni/harce/model) | Immutable Java 21 `record` DTOs (`Game`, `MatchRequest`, `RecommendationItem`, `RecommendationResponse`) |

---

## Engineering Highlights

- **Offline Feature Calibration (`offline/`):** Iteratively calibrated across stratified batches (`5 → 10 → 20 → 50 → 607`) using distribution diagnostics (`offline/analyze_batch.py`) to eliminate mid-scale clustering and logical anomalies.
- **Bounded Caching:** Uses **Caffeine** (`maximumSize=500`, `expireAfterWrite=5m`) instead of an unbounded map, preventing memory leaks under arbitrary query combinations.
- **Strict Input & Serialization Safety:** Rejects unknown JSON fields (`fail-on-unknown-properties: true`), float-as-int coercions, out-of-range weights (`[0.0, 1.0]`), and unknown dimensions/tags with clean `400 Bad Request` responses.
- **Lazy Explainability:** Top contributing reasons (`matchedReasons`) are computed only for the final top-K ranked candidates, not across all 607 games.
- **Observability:** Exposes request count, cache hits/misses, inference compute latency timer, and JVM metrics at `/actuator/prometheus`.

---

## API Examples

```bash
# 1. Catalog metadata (607 games, 24 dimensions, tags, models)
curl http://localhost:8082/api/metadata

# 2. Games similar to a chosen game (cosine or jaccard)
curl "http://localhost:8082/api/recommend/similar/GRA-PIASECKI1917-001?model=cosine&limit=5"

# 3. Match games to a scout meeting profile with a hard indoor filter
curl -X POST http://localhost:8082/api/recommend/match \
  -H "Content-Type: application/json" \
  -d '{
    "model": "cosine",
    "limit": 5,
    "desiredFeatures": { "harcowka": 1.0, "zmysly_umysl": 1.0, "bez_sprzetu": 1.0 },
    "minFilters": { "harcowka": 0.7 }
  }'
```

---

## Local Run & Tests

Requires only **JDK 21** (Gradle Wrapper included):

```powershell
# Run JUnit 5 + Mockito unit tests + Spring MockMvc integration tests
.\gradlew.bat test

# Start microservice locally on http://localhost:8082
.\gradlew.bat bootRun
```

---

## Lightweight VPS Deployment (Docker)

Multi-stage `eclipse-temurin:21-jre-alpine` image running as non-root user with OOM-safe JVM flags (`-Xms48m -Xmx96m -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError`) and built-in `/actuator/health` check:

```bash
docker build -t hareco .
docker run -d --name hareco --memory=220m -p 127.0.0.1:8082:8082 hareco
```
