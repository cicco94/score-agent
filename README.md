# score-agent

An AI agent for [NextNStream](https://nextnstream.web.app/) that answers natural-language questions
about game leaderboards, built with **Spring Boot 4**, **Spring AI** and a **local model on Ollama**.

> "Who is first in game 1?" · "How far is cicco94 from the top 10?"

The agent does not query the database: it calls **MCP tools** that wrap the existing
[score-manager](../score-manager) REST API, so the same tools can be reused by any MCP-compatible agent.

> **Status:** early development, learning project. See [PLAN.md](PLAN.md) for the roadmap and
> [PROGRESS.md](PROGRESS.md) for the current step.

## Architecture

```mermaid
flowchart LR
    UI[Angular MFE<br/>chat] -->|HTTP / SSE| A[score-agent<br/>Spring AI]
    A -->|MCP| M[score-mcp-server]
    M -->|REST| S[score-manager<br/>Cloud Run]
    S --> DB[(MongoDB)]
    A --> O[Ollama<br/>local model]
    A --> V[(MongoDB Atlas<br/>Vector Search)]
    A -.->|OTLP| G[Grafana Cloud]
```

Planned components not built yet: `score-mcp-server`, the chat micro-frontend, the LangGraph4j graph.

## Tech stack

- Java 27, Spring Boot 4.2.1
- Spring AI 2.1.1: Ollama chat model, MCP client, MongoDB Atlas vector store, chat memory
- Docker Compose for local services (Ollama, MongoDB Atlas local)
- Micrometer + OTLP → Grafana Cloud
- springdoc-openapi

## Prerequisites

- JDK 27
- Docker Desktop, running (services start automatically with the app)
- Enough RAM for the chosen model (see `docs/adr/0001-local-model.md`, coming in step 1)

## Run locally

```powershell
.\mvnw.cmd spring-boot:run
```

On Linux/macOS/Git Bash use `./mvnw spring-boot:run`.

On first start the Ollama container has no model; pull it once:

```powershell
docker compose exec ollama ollama pull <model>
```

Then open the API docs at http://localhost:8080/swagger-ui.html.

## Test

```powershell
.\mvnw.cmd verify
```

## Configuration

Settings live in `src/main/resources/application.yaml`. Secrets are never stored in the repository:
they come from environment variables (for example the Grafana Cloud OTLP credentials, as in score-manager).

## Project layout

```
score-agent/
├── AGENTS.md          instructions for AI coding agents (single source of truth)
├── CLAUDE.md          points to AGENTS.md
├── PLAN.md            roadmap, step by step
├── PROGRESS.md        current status
├── CHANGELOG.md
├── compose.yaml       Ollama + MongoDB Atlas local
├── pom.xml
└── src/
    ├── main/java/com/nextnstream/score_agent/
    └── main/resources/application.yaml
```

Folders such as `docs/adr/`, `docs/specs/` and `.claude/` are added when their step starts.

## Related projects

- [score-manager](../score-manager): leaderboard REST API (Spring Boot + MongoDB)
- [nextnstream-mfe-score-manager](../nextnstream-mfe-score-manager): leaderboard micro-frontend (Angular)
- [NextNStream](https://nextnstream.web.app/): the platform
