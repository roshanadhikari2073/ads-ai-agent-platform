package com.adsagent.controlplane.tools;

import com.adsagent.domain.campaign.CampaignEntity;
import com.adsagent.domain.campaign.CampaignService;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class CreateCampaignTool implements AgentTool {

    private final CampaignService campaignService;

    public CreateCampaignTool(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @Override
    public String action() {
        return "create_campaign";
    }

    @Override
    public String toolName() {
        return "CreateCampaignTool";
    }

    @Override
    public ToolExecutionResult execute(String tenantId, JsonNode parameters) {
        String name = requiredText(parameters, "name");
        BigDecimal budget = requiredNumber(parameters, "budget");
        String targetCountry = requiredText(parameters, "target_country");
        LocalDate startDate = optionalDate(parameters, "start_date");
        LocalDate endDate = optionalDate(parameters, "end_date");

        CampaignEntity campaign = campaignService.createCampaign(
            tenantId,
            new CampaignService.CreateCampaignCommand(
                name,
                budget,
                targetCountry,
                startDate,
                endDate
            )
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("campaign_id", campaign.getId());
        result.put("name", campaign.getName());
        result.put("budget", campaign.getBudget());
        result.put("status", campaign.getStatus());
        result.put("target_country", targetCountry);

        return new ToolExecutionResult(toolName(), result);
    }

    private String requiredText(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field) || !StringUtils.hasText(node.get(field).asText())) {
            throw new IllegalArgumentException("Missing required field: " + field);
        }
        return node.get(field).asText();
    }

    private BigDecimal requiredNumber(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field) || !node.get(field).isNumber()) {
            throw new IllegalArgumentException("Missing numeric field: " + field);
        }
        return node.get(field).decimalValue();
    }

    private LocalDate optionalDate(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field) || !StringUtils.hasText(node.get(field).asText())) {
            return null;
        }
        return LocalDate.parse(node.get(field).asText());
    }
}
