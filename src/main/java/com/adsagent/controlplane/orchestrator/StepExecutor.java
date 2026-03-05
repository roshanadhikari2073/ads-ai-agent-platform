package com.adsagent.controlplane.orchestrator;

import com.adsagent.controlplane.audit.AuditService;
import com.adsagent.controlplane.policy.PolicyDecision;
import com.adsagent.controlplane.policy.PolicyEngine;
import com.adsagent.controlplane.tools.ToolExecutionResult;
import com.adsagent.controlplane.tools.ToolInvocation;
import com.adsagent.controlplane.tools.ToolRouter;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class StepExecutor {

    private final PolicyEngine policyEngine;
    private final ToolRouter toolRouter;
    private final AuditService auditService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public StepExecutor(
        PolicyEngine policyEngine,
        ToolRouter toolRouter,
        AuditService auditService,
        JdbcTemplate jdbcTemplate,
        ObjectMapper objectMapper
    ) {
        this.policyEngine = policyEngine;
        this.toolRouter = toolRouter;
        this.auditService = auditService;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public ToolExecutionResult execute(AgentRun run, String userRole, ToolInvocation invocation) {
        UUID stepId = UUID.randomUUID();
        insertStep(stepId, run.getId(), invocation.action(), writeJson(invocation.parameters()), "STARTED");

        PolicyDecision decision = policyEngine.evaluate(userRole, invocation);
        if (!decision.allowed()) {
            Map<String, Object> deniedResult = Map.of("status", "DENIED", "reason", decision.reason());
            updateStep(stepId, "DENIED", writeJson(deniedResult));
            auditService.logToolAction(run.getId(), invocation.action(), invocation.parameters(), deniedResult);
            throw new IllegalStateException("Policy denied action: " + decision.reason());
        }

        try {
            ToolExecutionResult result = toolRouter.execute(invocation, run.getTenantId());
            updateStep(stepId, "SUCCEEDED", writeJson(result.payload()));
            auditService.logToolAction(run.getId(), result.toolName(), invocation.parameters(), result.payload());
            return result;
        } catch (RuntimeException ex) {
            Map<String, Object> failureResult = Map.of("status", "FAILED", "error", ex.getMessage());
            updateStep(stepId, "FAILED", writeJson(failureResult));
            auditService.logToolAction(run.getId(), invocation.action(), invocation.parameters(), failureResult);
            throw ex;
        }
    }

    private void insertStep(UUID stepId, UUID runId, String stepName, String inputJson, String status) {
        String sql = """
            INSERT INTO agent_run_step (id, run_id, step_name, input_payload, status, created_at, updated_at)
            VALUES (?, ?, ?, CAST(? AS jsonb), ?, ?, ?)
            """;
        Instant now = Instant.now();
        Timestamp timestamp = Timestamp.from(now);
        jdbcTemplate.update(sql, stepId, runId, stepName, inputJson, status, timestamp, timestamp);
    }

    private void updateStep(UUID stepId, String status, String outputJson) {
        String sql = """
            UPDATE agent_run_step
               SET status = ?, output_payload = CAST(? AS jsonb), updated_at = ?
             WHERE id = ?
            """;
        jdbcTemplate.update(sql, status, outputJson, Timestamp.from(Instant.now()), stepId);
    }

    private String writeJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize payload", e);
        }
    }
}
