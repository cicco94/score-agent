# AGENTS.md

Instructions for AI coding agents (Claude Code, Copilot, Cursor, Gemini…) working on this repository.
This file is the **single source of truth**: other agent files (`CLAUDE.md`, `GEMINI.md`, …) only point here.
Human-facing documentation lives in `README.md`.

## Project

**score-agent** is an AI agent for the NextNStream platform (https://nextnstream.web.app/).
It answers natural-language questions about game leaderboards ("who is first in game 1?",
"how far is cicco94 from the top 10?") by calling tools that wrap the existing **score-manager** REST API.

It is a learning project: it follows the roadmap in `PLAN.md`, one step at a time.
Current status is in `PROGRESS.md`; read it before starting any task.

## Stack

| Area | Choice |
|---|---|
| Language / runtime | Java 27 |
| Framework | Spring Boot 4.2.1 (Spring Framework 7) |
| AI | Spring AI 2.1.1 (BOM in `pom.xml`) |
| Model (local) | Ollama, started by Docker Compose |
| Tools | MCP client (`spring-ai-starter-mcp-client`) → `score-mcp-server` (not created yet) |
| RAG / vector store | MongoDB Atlas Vector Search (`mongodb/mongodb-atlas-local` in Docker Compose) |
| Chat memory | Spring AI chat memory repository (see "Known issues") |
| Observability | Micrometer → OTLP → Grafana Cloud, same as score-manager |
| API docs | springdoc-openapi (`/swagger-ui.html`) |
| Build | Maven wrapper |

Base package: `com.nextnstream.score_agent`.

## Commands

Use the Maven wrapper (`./mvnw` on Linux/macOS/Git Bash, `mvnw.cmd` on Windows PowerShell/cmd).

| Goal | Command |
|---|---|
| Run the app | `./mvnw spring-boot:run` |
| Run tests | `./mvnw test` |
| Full build | `./mvnw verify` |
| Package jar | `./mvnw package -DskipTests` |

`spring-boot-docker-compose` starts the services in `compose.yaml` (Ollama, MongoDB Atlas local)
automatically when the app starts, so **Docker must be running**. The Ollama container starts with
no model: pull it once (`docker compose exec ollama ollama pull <model>`) or set
`spring.ai.ollama.init.pull-model-strategy`.

## Architecture (target)

```
Angular MFE (chat) ──HTTP/SSE──► score-agent ──MCP──► score-mcp-server ──REST──► score-manager
                                   │  ChatClient, LangGraph4j, RAG, memory
                                   ├──► Ollama (local model)
                                   └──► MongoDB Atlas (vectors)
```

- `score-agent` never calls score-manager directly: every leaderboard access goes through an MCP tool.
- `score-mcp-server` and the Angular chat micro-frontend do not exist yet (see `PLAN.md`).

## Related repositories (sibling folders in `../`)

- `../score-manager`: Spring Boot 4 + MongoDB REST API, deployed on Cloud Run. **Read-only from here**:
  do not edit it while working on this repository unless the user asks.
- `../nextnstream-mfe-score-manager`: Angular 22 Native Federation micro-frontend showing leaderboards.
- `../nextnstream-shell`, `../nextnstream-ui`: Angular shell and shared UI library.

### score-manager API facts the agent depends on

- `GET /scores?gameId={long}&username={string}` → top 10 scores of the game, plus the user's best
  score as an 11th entry when outside the top 10. Both parameters are required.
- `POST /scores` with `{"gameId", "username", "score"}` → id of the new document (plain text).
- **Rate limit: 1 request per second per caller, per endpoint** (HTTP 429 otherwise). All agent
  traffic reaches score-manager as a single caller, so tool calls must retry with backoff or be cached.
- A `Score` has **no timestamp** and there is **no endpoint listing games or history**: questions about
  trends over time cannot be answered until score-manager is extended.

## Conventions

Follow the style of `../score-manager`:

- Lombok for boilerplate; constructor injection via `@RequiredArgsConstructor` and `final` fields.
- Layers: `controller` → `service` → client/tool; DTOs in `dto`, configuration in `config`.
- Every public class and endpoint has Javadoc; every REST endpoint has OpenAPI annotations.
- Configuration in `application.yaml`; secrets only from environment variables, with placeholders
  such as `${GRAFANA_OTLP_AUTH:}`.
- Every new agent, tool or graph node exposes metrics/traces with `gen_ai.*` names
  (OpenTelemetry GenAI semantic conventions; Spring AI observations already emit them).
- Tests: JUnit 5; integration tests with Testcontainers once added. A change is done only when
  `./mvnw verify` passes.
- Prompts live in `src/main/resources/prompts/` as files, not as long strings in Java code.

## Rules

- **Never** read, create or edit `.env` files or any file holding credentials; never print secrets.
- Never commit real URLs with credentials, API keys or tokens.
- Do not upgrade Spring Boot, Spring AI or Java versions without asking.
- Do not add a dependency without explaining why; record significant choices as an ADR in `docs/adr/`.
- Create documentation files only when the code they describe exists (see `PLAN.md`).
- After finishing a step or sub-task, update `PROGRESS.md`; user-visible changes go in `CHANGELOG.md`.

## Known issues (to fix in step 1)

- `spring-ai-starter-model-chat-memory-repository-jdbc` needs a JDBC `DataSource`, but the project has
  no relational database: the app will fail to start. Use the MongoDB chat memory repository instead,
  or add a database.
- `spring-boot-opentelemetry` is missing (score-manager needed it for OTLP export on Boot 4), and
  `management.otlp.*` is not configured yet.
- No Testcontainers dependencies yet.
- `compose.yaml` uses `:latest` image tags: pin versions for reproducible builds.
