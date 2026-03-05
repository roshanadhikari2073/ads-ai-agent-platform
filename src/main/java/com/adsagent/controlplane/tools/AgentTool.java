package com.adsagent.controlplane.tools;

import com.fasterxml.jackson.databind.JsonNode;

public interface AgentTool {

    String action();

    String toolName();

    ToolExecutionResult execute(String tenantId, JsonNode parameters);
}
