package com.adsagent.controlplane.tools;

import com.adsagent.domain.campaign.CampaignEntity;
import com.adsagent.domain.campaign.CampaignService;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class UpdateBudgetTool implements AgentTool {

    private final CampaignService campaignService;

    public UpdateBudgetTool(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

    @Override
    public String action() {
        return "update_budget";
    }

    @Override
    public String toolName() {
        return "UpdateBudgetTool";
    }

    @Override
    public ToolExecutionResult execute(String tenantId, JsonNode parameters) {
        String campaignId = requiredText(parameters, "campaign_id");
        BigDecimal budget = requiredNumber(parameters, "budget");

        CampaignEntity campaign = campaignService.updateBudget(tenantId, UUID.fromString(campaignId), budget);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("campaign_id", campaign.getId());
        result.put("updated_budget", campaign.getBudget());
        result.put("status", campaign.getStatus());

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
}
