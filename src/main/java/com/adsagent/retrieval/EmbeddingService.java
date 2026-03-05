package com.adsagent.retrieval;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);
    private static final int EMBEDDING_DIMENSION = 8;

    private final RestClient ollamaRestClient;
    private final String embeddingModel;

    public EmbeddingService(
        @Qualifier("ollamaRestClient") RestClient ollamaRestClient,
        @Value("${ollama.embedding-model}") String embeddingModel
    ) {
        this.ollamaRestClient = ollamaRestClient;
        this.embeddingModel = embeddingModel;
    }

    public List<Double> embed(String text) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", embeddingModel);
            payload.put("prompt", text);

            JsonNode response = ollamaRestClient.post()
                .uri("/api/embeddings")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(JsonNode.class);

            if (response != null && response.has("embedding") && response.get("embedding").isArray()) {
                List<Double> fullVector = new ArrayList<>();
                for (JsonNode value : response.get("embedding")) {
                    fullVector.add(value.asDouble());
                }
                return normalizeVector(fullVector);
            }

            return fallbackEmbedding(text);
        } catch (RuntimeException ex) {
            log.warn("Falling back to deterministic embedding: {}", ex.getMessage());
            return fallbackEmbedding(text);
        }
    }

    private List<Double> normalizeVector(List<Double> vector) {
        List<Double> normalized = new ArrayList<>(EMBEDDING_DIMENSION);
        for (int i = 0; i < EMBEDDING_DIMENSION; i++) {
            if (i < vector.size()) {
                normalized.add(vector.get(i));
            } else {
                normalized.add(0.0d);
            }
        }
        return normalized;
    }

    private List<Double> fallbackEmbedding(String text) {
        double[] dims = new double[EMBEDDING_DIMENSION];
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < bytes.length; i++) {
            int bucket = i % EMBEDDING_DIMENSION;
            dims[bucket] += (bytes[i] & 0xFF) / 255.0d;
        }

        List<Double> vector = new ArrayList<>(EMBEDDING_DIMENSION);
        double magnitude = 0.0d;
        for (double dim : dims) {
            magnitude += dim * dim;
        }
        magnitude = Math.sqrt(magnitude);
        if (magnitude == 0.0d) {
            magnitude = 1.0d;
        }

        for (double dim : dims) {
            vector.add(dim / magnitude);
        }
        return vector;
    }
}
