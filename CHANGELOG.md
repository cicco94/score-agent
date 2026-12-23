# Changelog

All notable changes to this project are documented in this file.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- One trace id per HTTP call, shared with score-manager: read from `traceparent` / `X-Cloud-Trace-Context` or
  created, written in every log line, returned in `X-Trace-Id` and sent to score-manager in `traceparent`.
- One log line per HTTP call received and per call to score-manager, without credentials; bodies only with
  `SCORE_AGENT_HTTP_LOG_BODIES=true`. JSON logs linked to the Cloud Run trace when deployed.
- CORS on `POST /chat` for the NextNStream frontends (same origins as score-manager,
  `score-agent.cors.allowed-origins`, overridable with `SCORE_AGENT_CORS_ALLOWED_ORIGINS`).
- Metrics to Grafana Cloud: model calls and tokens (`gen_ai.*`), tool executions, `/chat` latency and
  rate limiting; dashboard `docs/grafana/score-agent-ai.json`. Export is off unless
  `GRAFANA_OTLP_ENABLED=true` (set by `deploy.ps1`).
- Spring Boot 4.2.1 project with Spring AI 2.1.1 (Ollama, MongoDB Atlas vector store,
  chat memory), OTLP metrics and springdoc.
- Docker Compose services for Ollama and MongoDB Atlas local.
- Project documentation: `README.md`, `AGENTS.md`, `CLAUDE.md`, `PLAN.md`, `PROGRESS.md`.
- `POST /chat` endpoint: answers with the local model (`qwen3:4b`) and remembers the conversation
  through `conversationId`.
- GitHub Actions workflow running the tests; Testcontainers for MongoDB Atlas local.
- Leaderboard tool `get_leaderboard`: the agent reads score-manager's REST API (`GET /scores`), adds
  ranks and the player's position, and retries when the rate limit answers 429.
- `cloud` profile: Claude Haiku 5.5 via the Anthropic API instead of Ollama.
- `Dockerfile` and `deploy.ps1`: deploy on Cloud Run with the `cloud` profile.
- `POST /chat` rate limit: one message every 5 seconds per caller (`429` otherwise).
- `run-docker-compose.ps1` / `stop-docker-compose.ps1`, Open WebUI for trying the models.

### Changed

- Metrics are pushed to Grafana Cloud during requests instead of on a timer, which timed out on Cloud Run
  without CPU between requests.
- MongoDB settings renamed from `score-manager.mongodb.*` to `score-agent.mongodb.*`
  (`SCORE_AGENT_MONGODB_BASE_URI`).
- Chat memory stored in MongoDB instead of a JDBC database.
- Ollama runs on the NVIDIA GPU; Docker image versions are pinned.
- Models are pulled from Hugging Face.
- The system prompt now tells the model when to use the tool and never to invent data.
