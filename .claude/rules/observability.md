# Observability rules

Every new agent, tool or graph node must be measurable in Grafana with `gen_ai.*` names
(OpenTelemetry GenAI semantic conventions). Details and queries: `docs/observability.md`.

- **Model calls** go through `ChatModel` / `ChatClient`: Spring AI then emits `gen_ai.client.operation` and
  `gen_ai.client.token.usage`. Never call a model provider with a raw HTTP client or SDK.
- **Tools** are `@Tool` methods registered on the `ChatClient`: Spring AI emits `spring.ai.tool` with the tool
  name. Give every tool a stable `name` in snake_case: it becomes a metric label.
- **Custom steps** (graph nodes, retrieval, agents that are not a `ChatClient` call) are wrapped in a
  Micrometer `Observation` with `gen_ai.operation.name` (e.g. `invoke_agent`, `execute_tool`) and
  `gen_ai.system` as low-cardinality key values; add the observation name to
  `management.metrics.distribution.percentiles-histogram` for p95.
- **HTTP calls** to other services use the `RestClient.Builder` bean from Spring Boot, so they appear in
  `http.client.requests`.
- **Low cardinality only** in tags: model, tool, operation, status. Never user ids, conversation ids,
  usernames, prompts or answers (they explode the series count and may be personal data).
- Keep `spring.ai.chat.observations.log-prompt` and `log-completion` off.
- When a metric or tag is added or renamed, update `docs/observability.md` and
  `docs/grafana/score-agent-ai.json` in the same change.
