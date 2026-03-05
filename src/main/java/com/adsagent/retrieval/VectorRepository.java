package com.adsagent.retrieval;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.sql.Timestamp;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class VectorRepository {

    private final JdbcTemplate jdbcTemplate;

    public VectorRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void upsertEmbedding(UUID docId, List<Double> embedding) {
        String sql = """
            INSERT INTO embedding_vector (id, doc_id, embedding, created_at)
            VALUES (?, ?, CAST(? AS vector), ?)
            ON CONFLICT (doc_id)
            DO UPDATE SET embedding = EXCLUDED.embedding, created_at = EXCLUDED.created_at
            """;

        jdbcTemplate.update(
            sql,
            UUID.randomUUID(),
            docId,
            toVectorLiteral(embedding),
            Timestamp.from(Instant.now())
        );
    }

    public List<Map<String, Object>> searchSimilar(String tenantId, List<Double> queryEmbedding, int limit) {
        String vectorLiteral = toVectorLiteral(queryEmbedding);

        String sql = """
            SELECT kd.id,
                   kd.title,
                   kd.content,
                   (1 - (ev.embedding <=> CAST(? AS vector))) AS score
              FROM embedding_vector ev
              JOIN knowledge_doc kd ON kd.id = ev.doc_id
             WHERE kd.tenant_id = ?
             ORDER BY ev.embedding <=> CAST(? AS vector)
             LIMIT ?
            """;

        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("doc_id", rs.getObject("id", UUID.class));
            item.put("title", rs.getString("title"));
            item.put("content", rs.getString("content"));
            item.put("score", rs.getDouble("score"));
            return item;
        }, vectorLiteral, tenantId, vectorLiteral, limit);
    }

    private String toVectorLiteral(List<Double> values) {
        return values.stream()
            .map(v -> String.format(Locale.US, "%.8f", v))
            .collect(Collectors.joining(",", "[", "]"));
    }
}
