# score-agent

An AI agent for [NextNStream](https://nextnstream.web.app/) that answers natural-language questions
about game leaderboards, built with **Spring Boot 4**, **Spring AI** and a **local model on Ollama**.

> "Who is first in game 1?" · "How far is cicco94 from the top 10?"

The agent does not query the scores database: the model calls a **tool** (`get_leaderboard`) that
reads the public REST API of [score-manager](../score-manager), exactly like the NextNStream frontend.
score-manager knows nothing about AI: all the intelligence lives here.

> **Status:** early development, learning project. See [PLAN.md](PLAN.md) for the roadmap and
> [PROGRESS.md](PROGRESS.md) for the current step.

## Architecture

```mermaid
flowchart LR
    UI[Angular MFE<br/>chat] -->|HTTP / SSE| A[score-agent<br/>Spring AI]
    A -->|REST GET /scores| S[score-manager<br/>Cloud Run]
    S --> DB[(MongoDB<br/>scores)]
    A --> O[Ollama<br/>local model]
    A --> V[(MongoDB Atlas<br/>memory, vectors)]
    A -.->|OTLP| G[Grafana Cloud]
```

Planned components not built yet: the chat micro-frontend, the LangGraph4j graph.

By default the tool reads the score-manager deployed on Cloud Run. To use a local one on port 8081:

```powershell
$env:SCORE_MANAGER_URL = 'http://localhost:8081'
.\mvnw.cmd spring-boot:run
```

## Tech stack

- Java 27, Spring Boot 4.2.1
- Spring AI 2.1.1: Ollama chat model, tool calling (`@Tool`), MongoDB Atlas vector store, chat memory
- Docker Compose for local services (Ollama, MongoDB Atlas local)
- Micrometer + OTLP → Grafana Cloud
- springdoc-openapi

## Prerequisites

- JDK 27
- Docker Desktop, running (services start automatically with the app)
- Enough RAM for the chosen model (see `docs/adr/0001-local-model.md`, coming in step 1)

## Run locally

1. Start MongoDB Atlas local, Ollama and Open WebUI, and pull the models from Hugging Face if missing
   (the model names are read from `application.yaml`):

   ```powershell
   .\run-docker-compose.ps1
   ```

2. Start the app (it reuses the running containers):

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

   On Linux/macOS/Git Bash use `./mvnw spring-boot:run`.

3. Open the API docs at http://localhost:8080/swagger-ui.html, or try the models in Open WebUI at
   http://localhost:3000.

4. Stop the services when done (the downloaded models are kept in a Docker volume):

   ```powershell
   .\stop-docker-compose.ps1
   ```

Also open model-monitoring at http://localhost:3000.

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