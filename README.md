# ads-ai-agent-platform

A local prototype of a Campaign Management AI Agent backend architecture inspired by large ad platforms, designed to run on one machine.

## Architecture

This prototype keeps **control plane** and **data plane** separated within one Spring Boot application.

### Control Plane (`com.adsagent.controlplane`)

- **Orchestration**: `AgentOrchestrator`, `StepExecutor`, `AgentRun`
- **Policy**: `PolicyEngine` validates allowed actions before execution
- **Tools**: `ToolRouter`, `CreateCampaignTool`, `UpdateBudgetTool`
- **Audit**: `AuditService` stores immutable audit events for every agent action

### Data Plane (`com.adsagent.domain` + `com.adsagent.retrieval`)

- **Campaign domain**: campaign creation, budget updates, persistence
- **Retrieval**: embedding generation + pgvector similarity search
- **Outbox**: transactional outbox table + poller for event-driven processing without Kafka

### Infrastructure

- **PostgreSQL + pgvector** for OLTP + vector similarity
- **Redis** for caching, rate limiting, idempotency keys
- **Ollama** for local LLM calls over HTTP
- **Flyway** for schema migrations (`infrastructure/migrations`)

## Local Setup

### Prerequisites

- Java 17
- Maven 3.9+
- Docker + Docker Compose

### 1) Start Infrastructure

```bash
docker compose up -d
```

### 2) Pull Ollama models (first run)

```bash
docker exec -it ads-ollama ollama pull llama3.2
docker exec -it ads-ollama ollama pull nomic-embed-text
```

### 3) Create local env file and export variables

```bash
cp .env.example .env
```

Edit `.env` values for your local machine if needed.

```bash
set -a
source .env
set +a
```

### 4) Build and run Spring Boot app

```bash
mvn clean install
mvn spring-boot:run
```

Application runs at `http://localhost:8080`.

## Agent Flow (`POST /agent/run`)

1. Receive advertiser text input
2. Build execution context in orchestrator
3. Call Ollama (`/api/generate`) to convert prompt into structured action JSON
4. Validate JSON schema before execution
5. Route to tool via `ToolRouter`
6. Enforce policy via `PolicyEngine`
7. Execute domain service (`CampaignService`)
8. Write audit logs (`audit_event`) and outbox events (`outbox_event`)
9. Return execution result

## Example cURL Calls

### Health

```bash
curl localhost:8080/health
```

### Agent run (as requested)

```bash
curl -X POST localhost:8080/agent/run \
  -H "tenant-id: demo" \
  -H "user-role: advertiser" \
  -d '{"prompt":"Create hotel campaign in Seattle with $500 budget"}'
```

### Direct campaign create

```bash
curl -X POST localhost:8080/campaigns \
  -H "Content-Type: application/json" \
  -H "tenant-id: demo" \
  -d '{"name":"Seattle Hotels","budget":500,"targetCountry":"US"}'
```

## Database Tables

Created by `infrastructure/migrations/V1__initial_schema.sql`:

- `campaign`
- `audit_event`
- `agent_run`
- `agent_run_step`
- `outbox_event`
- `knowledge_doc`
- `embedding_vector`

## Future Scaling Plan

- Split control plane and data plane into separate deployable services
- Replace outbox poller with CDC/Kafka pipeline when throughput grows
- Add dedicated tool execution workers and dead-letter handling
- Introduce multi-tenant RBAC + policy-as-code engine
- Move embedding generation to async batch pipelines and larger vector dimensions
- Add OpenTelemetry traces, SLO-based alerts, and per-tenant quotas

## Final Run Commands

1. Start infrastructure:

```bash
docker compose up -d
```

2. Run Spring Boot app:

```bash
set -a && source .env && set +a
mvn spring-boot:run
```

3. Test agent endpoint:

```bash
curl -X POST localhost:8080/agent/run \
  -H "tenant-id: demo" \
  -H "user-role: advertiser" \
  -d '{"prompt":"Create hotel campaign in Seattle with $500 budget"}'
```
