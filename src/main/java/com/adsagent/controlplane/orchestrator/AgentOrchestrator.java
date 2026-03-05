package com.adsagent.controlplane.orchestrator;

import com.adsagent.controlplane.tools.ToolExecutionResult;
import com.adsagent.controlplane.tools.ToolInvocation;
import com.adsagent.llm.OllamaClient;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AgentOrchestrator {

    private final OllamaClient ollamaClient;
    private final StepExecutor stepExecutor;
    private final AgentRunRepository agentRunRepository;

    public AgentOrchestrator(
        OllamaClient ollamaClient,
        StepExecutor stepExecutor,
        AgentRunRepository agentRunRepository
    ) {
        this.ollamaClient = ollamaClient;
        this.stepExecutor = stepExecutor;
        this.agentRunRepository = agentRunRepository;
    }

    @Transactional
    public Map<String, Object> run(String tenantId, String userRole, String advertiserPrompt) {
        AgentRun run = new AgentRun();
        run.setTenantId(tenantId);
        run.setPrompt(advertiserPrompt);
        run.setStatus("RUNNING");
        run = agentRunRepository.saveAndFlush(run);

        try {
            JsonNode action = ollamaClient.generateAction(advertiserPrompt);
            ToolInvocation invocation = new ToolInvocation(
                action.get("action").asText(),
                action.get("parameters")
            );

            ToolExecutionResult executionResult = stepExecutor.execute(run, userRole, invocation);
            run.setStatus("SUCCEEDED");
            agentRunRepository.save(run);

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("run_id", run.getId());
            response.put("status", run.getStatus());
            response.put("action", invocation.action());
            response.put("tool", executionResult.toolName());
            response.put("result", executionResult.payload());
            return response;
        } catch (RuntimeException ex) {
            run.setStatus("FAILED");
            agentRunRepository.save(run);
            throw ex;
        }
    }
}
