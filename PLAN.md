# PLAN.md

Roadmap of the project. Each step lists its goal, what to build and the documentation files that are
created **in that step** (never earlier). Progress is tracked in `PROGRESS.md`.

## 0. Repository setup

- Spring Boot project generated from start.spring.io.
- `AGENTS.md` (single source of truth for agents), `CLAUDE.md` (`@AGENTS.md` only),
  `CLAUDE.local.md` (personal preferences, git-ignored).
- `README.md`, `CHANGELOG.md`, `PLAN.md`, `PROGRESS.md`.
- Later, only if another tool is used: one-line pointers to `AGENTS.md` in `GEMINI.md`,
  `.github/copilot-instructions.md`, `.cursor/rules/project.mdc`.

## 1. Local model (Hugging Face, Ollama, Spring AI)

- Choose a GGUF model with **tool calling** support and a quantization that fits the machine's RAM/VRAM.
- Fix the known issues listed in `AGENTS.md` so the app starts.
- First endpoint: `POST /chat` using `ChatClient` against Ollama, no tools yet.
- Docs: `docs/adr/0001-local-model.md`, skill `.claude/skills/setup-local-model/SKILL.md`
  (pull the model, check it with `ollama ps`).

## 2. MCP

- New project `score-mcp-server` (Spring Web + MCP Server, Streamable HTTP) wrapping score-manager
  with `RestClient`; tools such as `get_leaderboard(gameId, username)`.
- Handle score-manager's rate limit (1 req/s per caller): `@Retryable` with backoff and/or a short cache.
- score-agent connects to it with the MCP client.
- Docs: `docs/specs/mcp-tools.md` (parameters, responses, errors of each tool),
  `docs/adr/0002-mcp-streamable-http.md`, skill `new-mcp-tool/SKILL.md`.
- Open decision: extend score-manager with a timestamp and history/games endpoints, or keep tools
  limited to the current API.

## 3. RAG and memory

- Index game rules and FAQ in MongoDB Atlas Vector Search; answer with a retrieval advisor.
- Conversation memory per user (`conversationId`).
- Docs: `docs/adr/0003-mongodb-atlas-vector-search.md` (why Atlas instead of pgvector or a dedicated
  vector DB), `.claude/rules/rag.md` (fixed embedding dimension; re-index when the embedding model
  changes), skill `index-documents/SKILL.md`.

## 4. Observability

- Export metrics and traces over OTLP to Grafana Cloud: tokens, latency, tool calls, errors.
- Dashboard on the NextNStream Observability page.
- Docs: `docs/observability.md` (metrics and Grafana queries), `.claude/rules/observability.md`.

## 5. Orchestration with LangGraph4j

- Graph: router → leaderboard analyst (tools) → writer; shared state, checkpoints.
- Docs: `docs/specs/agent-graph.md` (Mermaid diagram), `docs/adr/0004-langgraph4j.md`,
  skill `new-graph-node/SKILL.md`, read-only subagent `.claude/agents/graph-reviewer.md`
  (checks every node has tests and metrics).

## 6. Angular UI

- New micro-frontend (Native Federation remote) with a chat that streams answers over SSE.
- CORS on score-agent with the same origins as score-manager.
- Docs: `frontend/AGENTS.md` in the micro-frontend repo, `.claude/rules/angular.md`.

## 7. n8n

- Weekly leaderboard report workflow calling score-agent.
- Docs: `docs/n8n/weekly-report.md` plus the exported workflow JSON.

## 8. Optional extensions

- A second agent in LangChain4j or LangGraph (Python), connected via MCP.
- Docs: an `AGENTS.md` per service, `docs/adr/0005-multi-framework-agents.md`.

## 9. Release

- From Ollama to an API model on Cloud Run; protect the chat endpoint (auth or rate limit).
- Docs: `docs/deployment.md`, subagent `.claude/agents/code-reviewer.md`, skill `release/SKILL.md`,
  final `README.md` with diagram, demo link and video.
