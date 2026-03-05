package com.adsagent.api;

import com.adsagent.controlplane.orchestrator.AgentOrchestrator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/agent")
public class AgentController {

    private final AgentOrchestrator orchestrator;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final int rateLimitPerMinute;

    public AgentController(
        AgentOrchestrator orchestrator,
        StringRedisTemplate redisTemplate,
        ObjectMapper objectMapper,
        @Value("${agent.rate-limit-per-minute}") int rateLimitPerMinute
    ) {
        this.orchestrator = orchestrator;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.rateLimitPerMinute = rateLimitPerMinute;
    }

    @PostMapping(value = "/run", consumes = {
        MediaType.APPLICATION_JSON_VALUE,
        MediaType.TEXT_PLAIN_VALUE,
        MediaType.APPLICATION_FORM_URLENCODED_VALUE,
        MediaType.ALL_VALUE
    })
    public ResponseEntity<?> run(
        @RequestHeader("tenant-id") String tenantId,
        @RequestHeader(value = "user-role", defaultValue = "advertiser") String userRole,
        @RequestHeader(value = "idempotency-key", required = false) String idempotencyKey,
        @RequestBody(required = false) String body
    ) {
        try {
            String prompt = extractPrompt(body);

            if (isRateLimited(tenantId)) {
                return ResponseEntity.status(429).body(Map.of(
                    "status", "RATE_LIMITED",
                    "message", "Too many requests for tenant in current minute"
                ));
            }

            String idempotencyCacheKey = null;
            if (StringUtils.hasText(idempotencyKey)) {
                idempotencyCacheKey = "agent:idempotency:%s:%s".formatted(tenantId, idempotencyKey);
                String cachedResult = redisTemplate.opsForValue().get(idempotencyCacheKey);
                if (cachedResult != null) {
                    return ResponseEntity.ok(readJson(cachedResult));
                }
            }

            Map<String, Object> result = orchestrator.run(tenantId, userRole, prompt);

            if (idempotencyCacheKey != null) {
                redisTemplate.opsForValue().set(idempotencyCacheKey, objectMapper.writeValueAsString(result), Duration.ofHours(24));
            }

            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                "status", "BAD_REQUEST",
                "message", ex.getMessage()
            ));
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(403).body(Map.of(
                "status", "POLICY_OR_EXECUTION_ERROR",
                "message", ex.getMessage()
            ));
        } catch (Exception ex) {
            return ResponseEntity.internalServerError().body(Map.of(
                "status", "INTERNAL_ERROR",
                "message", ex.getMessage()
            ));
        }
    }

    private String extractPrompt(String body) {
        if (!StringUtils.hasText(body)) {
            throw new IllegalArgumentException("Request body must include advertiser prompt");
        }

        String trimmed = body.trim();

        if (trimmed.startsWith("prompt=")) {
            return URLDecoder.decode(trimmed.substring("prompt=".length()), StandardCharsets.UTF_8);
        }

        if (trimmed.startsWith("{")) {
            try {
                JsonNode jsonNode = objectMapper.readTree(trimmed);
                if (!jsonNode.hasNonNull("prompt") || !StringUtils.hasText(jsonNode.get("prompt").asText())) {
                    throw new IllegalArgumentException("JSON body must include non-empty 'prompt'");
                }
                return jsonNode.get("prompt").asText();
            } catch (JsonProcessingException ignored) {
            }
        }

        if (!StringUtils.hasText(trimmed)) {
            throw new IllegalArgumentException("Prompt is empty");
        }

        return trimmed;
    }

    private boolean isRateLimited(String tenantId) {
        String minuteBucket = Instant.now().truncatedTo(ChronoUnit.MINUTES).toString();
        String key = "agent:rate:%s:%s".formatted(tenantId, minuteBucket);

        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, Duration.ofMinutes(2));
        }

        return count != null && count > rateLimitPerMinute;
    }

    private Object readJson(String json) {
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception ex) {
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("raw", json);
            return fallback;
        }
    }
}
