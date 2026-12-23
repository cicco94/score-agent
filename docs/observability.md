# Observability

score-agent pushes its metrics to **Grafana Cloud** over OTLP, like score-manager: Micrometer's OTLP
registry (`micrometer-registry-otlp`, with `spring-boot-starter-actuator` and `spring-boot-opentelemetry`)
sends them during requests, at most every 30 seconds. Series carry `job="nextnstream/score-agent"`
(`service.namespace` + `spring.application.name`).

Export is **off by default** (`GRAFANA_OTLP_ENABLED=false`), so local runs and tests need no credentials.
`deploy.ps1` turns it on in Cloud Run when the secret `grafana-otlp-auth` exists (the same one score-manager
uses).

## What is measured

Spring AI emits the AI metrics by itself, following the
[OpenTelemetry GenAI semantic conventions](https://opentelemetry.io/docs/specs/semconv/gen-ai/):
no code is needed, as long as model calls go through `ChatModel`/`ChatClient` and tools are `@Tool` methods.

| Metric (Micrometer name) | Type | What it tells | Main tags |
|---|---|---|---|
| `gen_ai.client.operation` | timer | Duration of **one model call** | `gen_ai.operation.name` (`chat`), `gen_ai.system` (`ollama`, `anthropic`), `gen_ai.request.model`, `gen_ai.response.model`, `error` |
| `gen_ai.client.token.usage` | counter | **Tokens** used, as reported by the model | same as above + `gen_ai.token.type` (`input`, `output`, `total`) |
| `spring.ai.chat.client` | timer | One `ChatClient` call: memory, model calls and tool calls together | `spring.ai.kind`, `gen_ai.operation.name` |
| `spring.ai.tool` | timer | Every **tool execution** | `spring.ai.tool.definition.name` (`get_leaderboard`) |
| `spring.ai.advisor` | timer | Every advisor (memory, logger) | `spring.ai.advisor.name` |
| `http.server.requests` | timer | `POST /chat` as seen by the caller, `429` included | `uri`, `status` |
| `http.client.requests` | timer | Calls to score-manager (`GET /scores`), `429` retries included | `client_name` (score-manager host), `status`; `uri` is `none` because the URI is built with a lambda |

Plus the usual JVM and MongoDB driver metrics. Timers have histogram buckets (`percentiles-histogram` in
`application.yaml`) for p50/p95 in Grafana.

Prompts and answers are **not** recorded (`spring.ai.chat.observations.log-prompt` and `log-completion`
stay `false`): they may contain what users write.

### Why a question needs several model calls

With a tool, one `POST /chat` = model call (the model asks for `get_leaderboard`) + tool execution + a second
model call (the model writes the answer). Compare `http.server.requests` with `gen_ai.client.operation`
to see where the time goes.

### VRAM

GPU memory is a **local** concern only: in the cloud the model runs at Anthropic. It is not exported to
Grafana; check it while the app runs:

```powershell
docker compose exec ollama ollama ps   # model loaded, size, "100% GPU"
nvidia-smi                             # VRAM used / total on the RTX 3060
```

## Names in Grafana (Prometheus)

Grafana Cloud stores OTLP metrics with Prometheus names: dots become underscores, timers get the unit
(`_milliseconds`) and `_bucket`/`_count`/`_sum`, counters get `_total`. Tags become labels the same way.

| Micrometer | In Grafana |
|---|---|
| `gen_ai.client.operation` | `gen_ai_client_operation_milliseconds_bucket` / `_count` / `_sum` |
| `gen_ai.client.token.usage` | `gen_ai_client_token_usage_total` |
| `spring.ai.tool` | `spring_ai_tool_milliseconds_*` |
| tag `gen_ai.request.model` | label `gen_ai_request_model` |

If a query returns nothing, check the exact name in **Explore → Metrics browser**, filtering on `gen_ai`
(the unit suffix depends on the OTLP translation settings of the stack).

## Queries

```promql
# Tokens per minute, by type
sum by (gen_ai_token_type) (rate(gen_ai_client_token_usage_total{job="nextnstream/score-agent"}[$__rate_interval])) * 60

# p95 of one model call, by model
histogram_quantile(0.95, sum by (le, gen_ai_request_model) (
  rate(gen_ai_client_operation_milliseconds_bucket{job="nextnstream/score-agent"}[$__rate_interval])))

# p95 of a whole answer (POST /chat)
histogram_quantile(0.95, sum by (le) (
  rate(http_server_requests_milliseconds_bucket{job="nextnstream/score-agent", uri="/chat", status="200"}[$__rate_interval])))

# Tool calls per minute, by tool
sum by (spring_ai_tool_definition_name) (rate(spring_ai_tool_milliseconds_count{job="nextnstream/score-agent"}[$__rate_interval])) * 60

# Messages rejected by the rate limiter
sum(increase(http_server_requests_milliseconds_count{job="nextnstream/score-agent", uri="/chat", status="429"}[$__range]))

# score-manager rate limit hit by the tool (then retried)
sum(increase(http_client_requests_milliseconds_count{job="nextnstream/score-agent", client_name=~"score-manager.*", status="429"}[$__range]))
```

Cost estimate: multiply input and output tokens by the model's prices (Claude console, *Usage* and
*Cost* pages give the exact figure).

## Dashboard

[`grafana/score-agent-ai.json`](grafana/score-agent-ai.json) holds the panels above. Import it in Grafana:
**Dashboards → New → Import → Upload JSON**, then pick the Prometheus data source of the stack
(`grafanacloud-…-prom`).

The *NextNStream · Service details* dashboard (`nextnstream-cloudrun`) filters its panels on
`service_namespace="nextnstream", service_name=~"$service"`. Its `service` variable is read from the
Synthetic Monitoring checks (`sm_check_info{app="nextnstream"}`), so score-agent appears there only with a
check of its own or with the variable read from the metrics instead
(`label_values(process_uptime_milliseconds{service_namespace="nextnstream"}, service_name)`).

## Logs and traceId

One `traceId` follows a call from `POST /chat` to every request it causes on score-manager.

- `logging/HttpLoggingFilter` takes the id from `traceparent`, or from `X-Cloud-Trace-Context`, or creates one. It
  puts it in the MDC, returns it in the `X-Trace-Id` header and logs one line per call: caller (IP, user agent,
  origin, referer), request, status, duration.
- `logging/TracePropagationInterceptor`, used by `ScoreManagerClient`, sends a W3C `traceparent` with the same id
  and a new parent id on every attempt, `429` retries included, and logs one `Outgoing …` line per attempt.
- **Other threads:** today tools and retries run on the request thread. Streamed answers run tools on a Reactor
  thread and `@Async` work runs on Spring's task executor: `logging/TracingConfig` and
  `spring.reactor.context-propagation: auto` copy the id there. Threads started by hand (`new Thread`,
  `CompletableFuture` without that executor) do not get it: score-manager then receives a new, unrelated trace.

This is log correlation only: score-agent does not export spans.

**What is not logged.** `Authorization`, cookies and other headers never are; query parameters that look like
credentials (`token`, `key`, `password`…) are masked. Bodies of `POST /chat` hold what users write, so they are
off by default: `SCORE_AGENT_HTTP_LOG_BODIES=true` logs them, cut at 2000 bytes and not masked. It also buffers
the response, so do not combine it with streaming. Logs contain IP addresses, and usernames in the
`GET /scores` URLs.

Locally logs are plain text with the id in brackets. `deploy.ps1` switches them to JSON on Cloud Run
(`logging/CloudLoggingFormatter`), linked to the Cloud Run request log. In Logs Explorer, with both services
deployed in the same project:

```
-- everything generated by one call, in score-agent and score-manager
trace="projects/score-manager-516407/traces/<traceId>"

-- calls to score-manager rejected by its rate limit
resource.labels.service_name="score-agent" AND jsonPayload.httpClient.status=429
```

## Setup on Cloud Run

Nothing to do if score-manager already exports metrics: `deploy.ps1` links the secret `grafana-otlp-auth`
(Base64 of `<instance id>:<token>`, token scope `metrics:write`) as `GRAFANA_OTLP_AUTH`, sets
`GRAFANA_OTLP_ENABLED=true` and grants the runtime service account access to it. Without that secret it
deploys without metrics and prints a warning.

Locally, to try the export (the token is read only into the current terminal):

```powershell
$env:GRAFANA_OTLP_ENABLED = 'true'; $env:DEPLOYMENT_ENVIRONMENT = 'local'
$env:GRAFANA_OTLP_AUTH = Read-Host 'Base64 of instanceId:token'
.\mvnw.cmd spring-boot:run
```

!!! note "Cloud Run and idle instances"
    With request-based billing (`--cpu-throttling`) Cloud Run gives the container CPU only while it serves
    a request, so a background push would time out. The app pushes at the end of a request instead, at most
    once per `step` (30 s), and once more on shutdown (`metrics/RequestDrivenOtlpMeterRegistry`). A push can
    delay that response by at most 2 seconds. While nobody calls the service, graphs have gaps.
