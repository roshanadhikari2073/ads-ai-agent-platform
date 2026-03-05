package com.adsagent.controlplane.tools;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class ToolRouter {

    private final Map<String, AgentTool> toolsByAction;

    public ToolRouter(List<AgentTool> tools) {
        this.toolsByAction = new HashMap<>();
        for (AgentTool tool : tools) {
            toolsByAction.put(tool.action(), tool);
        }
    }

    public ToolExecutionResult execute(ToolInvocation invocation, String tenantId) {
        AgentTool tool = toolsByAction.get(invocation.action());
        if (tool == null) {
            throw new IllegalArgumentException("No tool registered for action: " + invocation.action());
        }
        return tool.execute(tenantId, invocation.parameters());
    }
}
