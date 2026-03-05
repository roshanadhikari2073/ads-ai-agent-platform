package com.adsagent.controlplane.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository auditEventRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditEventRepository auditEventRepository, ObjectMapper objectMapper) {
        this.auditEventRepository = auditEventRepository;
        this.objectMapper = objectMapper;
    }

    public void logToolAction(UUID runId, String toolName, JsonNode inputPayload, Object resultPayload) {
        AuditEvent event = new AuditEvent();
        event.setRunId(runId);
        event.setToolName(toolName);
        event.setInputPayload(writeJsonNode(inputPayload));
        event.setResultPayload(writeJsonNode(resultPayload));

        auditEventRepository.save(event);
        log.info("Audit event stored runId={} toolName={}", runId, toolName);
    }

    private JsonNode writeJsonNode(Object payload) {
        return objectMapper.valueToTree(payload);
    }
}
