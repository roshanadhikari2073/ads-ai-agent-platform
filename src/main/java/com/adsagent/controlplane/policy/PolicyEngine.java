package com.adsagent.controlplane.policy;

import com.adsagent.controlplane.tools.ToolInvocation;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class PolicyEngine {

    private static final Set<String> ALLOWED_ROLES = Set.of("advertiser", "ops", "admin");

    public PolicyDecision evaluate(String userRole, ToolInvocation invocation) {
        String normalizedRole = userRole == null ? "" : userRole.toLowerCase(Locale.ROOT);
        if (!ALLOWED_ROLES.contains(normalizedRole)) {
            return PolicyDecision.deny("role_not_allowed");
        }

        BigDecimal budget = extractBudget(invocation.parameters());

        if ("create_campaign".equals(invocation.action())
            && "advertiser".equals(normalizedRole)
            && budget != null
            && budget.compareTo(new BigDecimal("50000")) > 0) {
            return PolicyDecision.deny("budget_limit_exceeded_for_advertiser");
        }

        if ("update_budget".equals(invocation.action())
            && "advertiser".equals(normalizedRole)
            && budget != null
            && budget.compareTo(new BigDecimal("10000")) > 0) {
            return PolicyDecision.deny("update_budget_limit_exceeded_for_advertiser");
        }

        return PolicyDecision.allow();
    }

    private BigDecimal extractBudget(JsonNode parameters) {
        if (parameters == null || !parameters.has("budget") || parameters.get("budget").isNull()) {
            return null;
        }
        return parameters.get("budget").decimalValue();
    }
}
