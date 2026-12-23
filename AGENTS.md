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
| Model (local) | Qwen3 4B Q4_K_M from Hugging Face (`hf.co/Qwen/Qwen3-4B-GGUF:Q4_K_M`) on Ollama (GPU, 8k context, thinking off); embeddings `hf.co/nomic-ai/nomic-embed-text-v1.5-GGUF:Q8_0` |
| Model (cloud) | Claude Haiku 5.5 (`claude-haiku-5-5`) via `spring-ai-starter-model-anthropic`, profile `cloud` (`application-cloud.yaml`); see `docs/adr/0003-chat-model-local-and-cloud.md` |
| Tools | Spring AI `@Tool` (`tools/LeaderboardTools`) → `RestClient` (`client/ScoreManagerClient`) → score-manager's `GET /scores` |
| RAG / vector store | MongoDB Atlas Vector Search (`mongodb/mongodb-atlas-local` in Docker Compose) |
| Chat memory | `MessageChatMemoryAdvisor` + MongoDB chat memory repository, keyed by `conversationId` |
| Observability | Micrometer → OTLP → Grafana Cloud, same as score-manager; `gen_ai.*` metrics from Spring AI (`docs/observability.md`) |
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
| Start local services + pull missing models | `.\run-docker-compose.ps1` |
| Stop local services (models kept) | `.\stop-docker-compose.ps1` |
| Build and deploy on Cloud Run (profile `cloud`) | `.\deploy.ps1` |

Models are pulled from **Hugging Face** (`hf.co/<user>/<repo>:<quantization>`), not from the Ollama
registry, which is not reachable from the Docker network. `run-docker-compose.ps1` reads the model
names from `application.yaml`, so change them only there. A GGUF from Hugging Face brings its own chat
template: check that `ollama show <model>` lists `tools` before using it as the chat model.

`spring-boot-docker-compose` starts the services in `compose.yaml` (Ollama, MongoDB Atlas local)
automatically when the app starts, so **Docker must be running**. The Ollama container starts with
no model: pull it once (`docker compose exec ollama ollama pull <model>`) or set
`spring.ai.ollama.init.pull-model-strategy`.

The Ollama service in `compose.yaml` reserves the NVIDIA GPU: it does not start on a machine without one.

**Spring AI 2.x property names:** Ollama model options sit directly under `spring.ai.ollama.chat`
and `spring.ai.ollama.embedding` (`model`, `num-ctx`, `think`), with no `.options` level. Many
tutorials show the 1.x names, which are silently ignored. When unsure, check the `*Properties`
class in the auto-configuration sources jar.

## Architecture (target)

```
Angular MFE (chat) ──HTTP/SSE──► score-agent ──REST GET /scores──► score-manager ──► MongoDB (scores)
                                   │  ChatClient + @Tool, LangGraph4j, RAG, memory
                                   ├──► Ollama (local model)
                                   └──► MongoDB Atlas (chat memory, vectors)
```

- score-manager is a plain REST API that knows nothing about AI: **all the AI lives in score-agent**,
  which is just one more client of score-manager, like the Angular micro-frontend.
  See `docs/adr/0002-leaderboard-tools-over-rest.md`.
- The model never calls score-manager: it asks to call a `@Tool` method of `tools/LeaderboardTools`,
  which uses `client/ScoreManagerClient`. Tools are read-only. `ChatClientConfig` registers them with
  `defaultTools`.
- Tools add the rank of each entry: a 4B model often miscounts list items.
- Two chat starters (Ollama, Anthropic) are on the classpath: `spring.ai.model.chat` must always name one,
  otherwise both activate and the `ChatClient.Builder` fails. Default `ollama`; `anthropic` in the cloud profile.
- `POST /chat` is rate limited with `@RateLimit` (`aspect/RateLimitAspect`, copied from score-manager):
  one message every 5 seconds per caller, in memory, per instance.
- One `traceId` per HTTP call, shared with score-manager (`logging/`): `HttpLoggingFilter` reads or creates it and
  logs the call, `TracePropagationInterceptor` sends it in `traceparent`. Add that interceptor to every new client
  of our own services, never to third-party ones. Run work on other threads with Reactor or Spring's task
  executor, which keep the id. See `docs/observability.md`.
- CORS: `config/CorsConfig` allows `POST /chat` from `score-agent.cors.allowed-origins` (same list as
  score-manager). A first chat card lives in `../nextnstream-mfe-score-manager`; the dedicated chat
  micro-frontend with SSE (PLAN step 6) does not exist yet.

### Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `SCORE_AGENT_CORS_ALLOWED_ORIGINS` | the NextNStream frontends | Browser origins allowed to call `POST /chat` (`score-agent.cors.allowed-origins`) |
| `SCORE_AGENT_HTTP_LOG_BODIES` | `false` | Logs the bodies of HTTP calls: they hold what users write |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE` | none (plain text) | JSON logs for Google Cloud Logging, set by `deploy.ps1` |
| `SCORE_AGENT_GCP_PROJECT` | empty | Project id that links logs to the Cloud Run trace, set by `deploy.ps1` |
| `SCORE_MANAGER_URL` | the Cloud Run deployment | Base URL of score-manager's REST API (`http://localhost:8081` for a local one) |
| `SPRING_PROFILES_ACTIVE` | none | `cloud` on Cloud Run: Claude instead of Ollama, no Docker Compose, no vector store |
| `ANTHROPIC_API_KEY` | empty | Anthropic key, cloud profile only (Secret Manager secret `anthropic-api-key`, asked by `deploy.ps1`) |
| `SCORE_AGENT_MONGODB_BASE_URI` | placeholder | MongoDB Atlas connection string without options (`score-agent.mongodb.base-uri` in `application-local.yaml`; Secret Manager secret `score-agent-mongodb-uri`, asked by `deploy.ps1`) |

## Related repositories (sibling folders in `../`)

- `../score-manager`: Spring Boot 4 + MongoDB REST API, deployed on Cloud Run. **Read-only from here**:
  do not edit it while working on this repository unless the user asks.
- `../nextnstream-mfe-score-manager`: Angular 22 Native Federation micro-frontend showing leaderboards.
- `../nextnstream-shell`, `../nextnstream-ui`: Angular shell and shared UI library.

### score-manager API facts the agent depends on

- `GET /scores?gameId={long}&username={string}` → top 10 scores of the game, highest first, plus the
  user's best score as an 11th entry when outside the top 10. Both parameters are required; an empty
  `username` returns the top 10 only. The exact position outside the top 10 is not available.
- **Rate limit: 1 request per second per caller, per endpoint** (HTTP 429 otherwise). All agent traffic
  is a single caller: `ScoreManagerClient` retries on 429 with `@Retryable` (`@EnableResilientMethods`
  in `config/ResilienceConfig`).
- There is no endpoint listing games or history: questions about trends over time cannot be answered.

## Conventions

Follow the style of `../score-manager`:

- Lombok for boilerplate; constructor injection via `@RequiredArgsConstructor` and `final` fields.
- Layers: `controller` → `service` → client/tool; DTOs in `dto`, configuration in `config`.
- Every public class and endpoint has Javadoc; every REST endpoint has OpenAPI annotations.
- Configuration in `application.yaml`; secrets only from environment variables, with placeholders
  such as `${GRAFANA_OTLP_AUTH:}`.
- Every new agent, tool or graph node exposes metrics/traces with `gen_ai.*` names
  (OpenTelemetry GenAI semantic conventions; Spring AI observations already emit them).
  Rules in `.claude/rules/observability.md`, metrics and Grafana queries in `docs/observability.md`.
- Tests: JUnit 5. Controllers with `@WebMvcTest` + `@MockitoBean`; services with a fake `ChatModel`
  (no Ollama needed); integration tests with Testcontainers (`TestcontainersConfiguration`, MongoDB
  Atlas local). A change is done only when `./mvnw verify` passes.
- Prompts live in `src/main/resources/prompts/` as files, not as long strings in Java code.

## Rules

- **Never** read, create or edit `.env` files or any file holding credentials; never print secrets.
- Never commit real URLs with credentials, API keys or tokens.
- Do not upgrade Spring Boot, Spring AI or Java versions without asking.
- Do not add a dependency without explaining why; record significant choices as an ADR in `docs/adr/`.
- Create documentation files only when the code they describe exists (see `PLAN.md`).
- After finishing a step or sub-task, update `PROGRESS.md`; user-visible changes go in `CHANGELOG.md`.

## Known issues

None at the moment.
