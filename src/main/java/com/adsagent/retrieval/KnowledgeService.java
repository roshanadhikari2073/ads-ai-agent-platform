package com.adsagent.retrieval;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.sql.Timestamp;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeService {

    private final JdbcTemplate jdbcTemplate;
    private final EmbeddingService embeddingService;
    private final VectorRepository vectorRepository;

    public KnowledgeService(
        JdbcTemplate jdbcTemplate,
        EmbeddingService embeddingService,
        VectorRepository vectorRepository
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.embeddingService = embeddingService;
        this.vectorRepository = vectorRepository;
    }

    @Transactional
    public UUID indexDocument(String tenantId, String title, String content) {
        UUID docId = UUID.randomUUID();
        String sql = """
            INSERT INTO knowledge_doc (id, tenant_id, title, content, created_at)
            VALUES (?, ?, ?, ?, ?)
            """;

        jdbcTemplate.update(sql, docId, tenantId, title, content, Timestamp.from(Instant.now()));
        vectorRepository.upsertEmbedding(docId, embeddingService.embed(content));
        return docId;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> retrieve(String tenantId, String query, int limit) {
        return vectorRepository.searchSimilar(tenantId, embeddingService.embed(query), limit);
    }
}
