package com.adsagent.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

@Component
public class OllamaClient {

    private static final Logger log = LoggerFactory.getLogger(OllamaClient.class);
    private static final Pattern BUDGET_PATTERN =
        Pattern.compile("(?i)(?:\\$\\s*|budget\\s*(?:of\\s*)?)(\\d+(?:\\.\\d+)?)");
    private static final Pattern CITY_PATTERN =
        Pattern.compile("(?i)\\bin\\s+([A-Za-z][A-Za-z\\s-]{1,40})");
    private static final Pattern UUID_PATTERN =
        Pattern.compile("(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b");

    private static final String ACTION_SCHEMA = """
        {
          "$schema": "https://json-schema.org/draft/2020-12/schema",
          "type": "object",
          "required": ["action", "parameters"],
          "additionalProperties": false,
          "properties": {
            "action": {
              "type": "string",
              "enum": ["create_campaign", "update_budget"]
            },
            "parameters": {
              "type": "object"
            }
          }
        }
        """;

    private final RestClient ollamaRestClient;
    private final ObjectMapper objectMapper;
    private final String model;
    private final JsonSchema actionSchema;

    public OllamaClient(
        @Qualifier("ollamaRestClient") RestClient ollamaRestClient,
        ObjectMapper objectMapper,
        @Value("${ollama.model}") String model
    ) {
        this.ollamaRestClient = ollamaRestClient;
        this.objectMapper = objectMapper;
        this.model = model;
        this.actionSchema = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)
            .getSchema(ACTION_SCHEMA);
    }

    public JsonNode generateAction(String advertiserPrompt) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("model", model);
            payload.put("stream", false);
            payload.put("format", "json");
            payload.put("prompt", buildPrompt(advertiserPrompt));

            JsonNode response = ollamaRestClient.post()
                .uri("/api/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .body(JsonNode.class);

            if (response == null || !response.hasNonNull("response")) {
                throw new IllegalStateException("Ollama returned an empty response payload");
            }

            JsonNode actionNode = parseActionJson(response.get("response").asText());
            validateSchema(actionNode);
            validateActionSpecificFields(actionNode);
            return actionNode;
        } catch (RuntimeException ex) {
            log.warn("Falling back to deterministic action extraction: {}", ex.getMessage());
            return fallbackAction(advertiserPrompt);
        }
    }

    private String buildPrompt(String advertiserPrompt) {
        return """
            Convert advertiser request into campaign JSON configuration.
            Return only JSON and no markdown.

            Valid output schema:
            {
              "action": "create_campaign" | "update_budget",
              "parameters": { ... }
            }

            Rules:
            - For create_campaign include parameters: name (string), budget (number), target_country (string).
            - Optional for create_campaign: start_date and end_date in YYYY-MM-DD.
            - For update_budget include parameters: campaign_id (UUID string), budget (number).
            - Keep values concrete and executable.

            Advertiser request:
            %s
            """.formatted(advertiserPrompt);
    }

    private JsonNode parseActionJson(String raw) {
        try {
            return objectMapper.readTree(raw);
        } catch (JsonProcessingException ignored) {
            int start = raw.indexOf('{');
            int end = raw.lastIndexOf('}');
            if (start < 0 || end <= start) {
                throw new IllegalStateException("Ollama response does not contain JSON object");
            }
            try {
                return objectMapper.readTree(raw.substring(start, end + 1));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Ollama response JSON parsing failed", e);
            }
        }
    }

    private void validateSchema(JsonNode actionNode) {
        Set<ValidationMessage> errors = actionSchema.validate(actionNode);
        if (!errors.isEmpty()) {
            throw new IllegalStateException("LLM action schema validation failed: " + errors);
        }
    }

    private void validateActionSpecificFields(JsonNode actionNode) {
        String action = actionNode.get("action").asText();
        JsonNode parameters = actionNode.get("parameters");

        if ("create_campaign".equals(action)) {
            requireText(parameters, "name");
            requireNumber(parameters, "budget");
            requireText(parameters, "target_country");
        }

        if ("update_budget".equals(action)) {
            requireText(parameters, "campaign_id");
            requireNumber(parameters, "budget");
        }
    }

    private void requireText(JsonNode parameters, String field) {
        if (parameters == null || !parameters.hasNonNull(field)
            || !StringUtils.hasText(parameters.get(field).asText())) {
            throw new IllegalStateException("LLM action missing field: " + field);
        }
    }

    private void requireNumber(JsonNode parameters, String field) {
        if (parameters == null || !parameters.hasNonNull(field) || !parameters.get(field).isNumber()) {
            throw new IllegalStateException("LLM action missing numeric field: " + field);
        }
    }

    private JsonNode fallbackAction(String advertiserPrompt) {
        String lowerPrompt = advertiserPrompt == null ? "" : advertiserPrompt.toLowerCase(Locale.ROOT);

        if (lowerPrompt.contains("update budget") || lowerPrompt.contains("set budget")) {
            return fallbackUpdateBudget(advertiserPrompt);
        }
        return fallbackCreateCampaign(advertiserPrompt);
    }

    private JsonNode fallbackCreateCampaign(String advertiserPrompt) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("action", "create_campaign");

        ObjectNode parameters = root.putObject("parameters");
        parameters.put("name", inferCampaignName(advertiserPrompt));
        parameters.put("budget", inferBudget(advertiserPrompt));
        parameters.put("target_country", inferCountry(advertiserPrompt));
        return root;
    }

    private JsonNode fallbackUpdateBudget(String advertiserPrompt) {
        Matcher uuidMatcher = UUID_PATTERN.matcher(advertiserPrompt);
        if (!uuidMatcher.find()) {
            throw new IllegalStateException("Unable to infer campaign_id for update_budget action");
        }

        ObjectNode root = objectMapper.createObjectNode();
        root.put("action", "update_budget");

        ObjectNode parameters = root.putObject("parameters");
        parameters.put("campaign_id", uuidMatcher.group());
        parameters.put("budget", inferBudget(advertiserPrompt));
        return root;
    }

    private double inferBudget(String prompt) {
        Matcher matcher = BUDGET_PATTERN.matcher(prompt);
        if (matcher.find()) {
            return Double.parseDouble(matcher.group(1));
        }
        return 500.0d;
    }

    private String inferCampaignName(String prompt) {
        Matcher matcher = CITY_PATTERN.matcher(prompt);
        if (matcher.find()) {
            String city = matcher.group(1).trim();
            String normalizedCity = city.substring(0, 1).toUpperCase(Locale.ROOT)
                + city.substring(1).toLowerCase(Locale.ROOT);
            return normalizedCity + " Campaign";
        }
        return "Generated Campaign";
    }

    private String inferCountry(String prompt) {
        String lowerPrompt = prompt.toLowerCase(Locale.ROOT);
        if (lowerPrompt.contains("uk")) {
            return "UK";
        }
        if (lowerPrompt.contains("canada") || lowerPrompt.contains(" ca ")) {
            return "CA";
        }
        if (lowerPrompt.contains("australia") || lowerPrompt.contains(" au ")) {
            return "AU";
        }
        return "US";
    }
}
