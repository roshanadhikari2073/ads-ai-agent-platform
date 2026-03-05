CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS campaign (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(128) NOT NULL,
    name VARCHAR(255) NOT NULL,
    budget NUMERIC(12,2) NOT NULL,
    status VARCHAR(32) NOT NULL,
    start_date DATE,
    end_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_campaign_tenant ON campaign (tenant_id);

CREATE TABLE IF NOT EXISTS agent_run (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(128) NOT NULL,
    prompt TEXT NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS agent_run_step (
    id UUID PRIMARY KEY,
    run_id UUID NOT NULL REFERENCES agent_run(id) ON DELETE CASCADE,
    step_name VARCHAR(100) NOT NULL,
    input_payload JSONB,
    output_payload JSONB,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_agent_run_step_run_id ON agent_run_step (run_id);

CREATE TABLE IF NOT EXISTS audit_event (
    id UUID PRIMARY KEY,
    run_id UUID REFERENCES agent_run(id) ON DELETE SET NULL,
    tool_name VARCHAR(100) NOT NULL,
    input_payload JSONB,
    result_payload JSONB,
    timestamp TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS outbox_event (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    processed_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_outbox_event_status_created ON outbox_event (status, created_at);

CREATE TABLE IF NOT EXISTS knowledge_doc (
    id UUID PRIMARY KEY,
    tenant_id VARCHAR(128) NOT NULL,
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS embedding_vector (
    id UUID PRIMARY KEY,
    doc_id UUID NOT NULL UNIQUE REFERENCES knowledge_doc(id) ON DELETE CASCADE,
    embedding VECTOR(8) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
