# PROGRESS.md

Where the project stands. Update it at the end of every work session.

**Current step:** 4. Observability (code written, to be verified); earlier steps have open items

## Done

- [x] Step 4: metrics to Grafana Cloud verified (`gen_ai_client_*`, `spring_ai_tool_*`); private dashboard
      `nextnstream-cloudrun` v12: `service` variable read from metrics, new row "AI (Spring AI · gen_ai)"
- [x] Spring Boot 4.2.1 project generated (Java 27, Spring AI 2.1.1, Ollama,
      MongoDB Atlas vector store, OTLP metrics, springdoc)
- [x] Initial documentation: `AGENTS.md`, `CLAUDE.md`, `CLAUDE.local.md`, `README.md`,
      `PLAN.md`, `PROGRESS.md`, `CHANGELOG.md`
- [x] CI on GitHub Actions: Maven wrapper executable, tests with Testcontainers (MongoDB Atlas local)
- [x] Chat memory on MongoDB instead of JDBC
- [x] Image tags pinned in `compose.yaml`; Ollama uses the RTX 3060 GPU; models in a Docker volume
- [x] Models pulled from Hugging Face (Ollama registry not reachable); `run-docker-compose.ps1` /
      `stop-docker-compose.ps1`; Open WebUI on the `tools` profile
- [x] `POST /chat` endpoint: `ChatController` → `ChatService` → `ChatClient` with system prompt
      (`prompts/system.st`) and conversation memory (`conversationId`)
- [x] Unit tests: `ChatControllerTest` (MockMvc), `ChatServiceTest` (fake `ChatModel`, memory checks)
- [x] Step 2 code: `@Tool get_leaderboard` → `ScoreManagerClient` (`GET /scores`, retry on 429);
      score-manager unchanged; ADR 0002
- [x] Cloud profile: Claude Haiku 5.5 via API (`application-cloud.yaml`), embeddings/vector store off in
      the cloud; `@RateLimit` on `POST /chat` (5 s per caller); ADR 0003
- [x] `Dockerfile` and `deploy.ps1` (private Cloud Run service, max 1 instance); MongoDB settings renamed
      to `score-agent.mongodb.*`, unused CORS properties removed

- [x] CORS on `POST /chat` (`config/CorsConfig`, same origins as score-manager), `CorsConfigTest`;
      first chat UI in `../nextnstream-mfe-score-manager` (card "Ask the agent")

- [x] Shared trace id with score-manager and HTTP logs (`logging/`, `docs/observability.md`); tested locally,
      not deployed

## Next

- [ ] Deploy score-manager (branch `feat/http-request-tracing`) and score-agent, then check in Logs Explorer that
      one `trace=` filter shows both services
- [ ] Redeploy with `.\deploy.ps1` so the CORS headers reach Cloud Run

- [ ] Step 4: decide whether the public dashboard copy shows the AI row (tokens are usage data)
- [ ] `./mvnw verify` (new: `CloudProfileTests`, `RateLimitAspectTest`)
- [ ] First deploy: Anthropic key, MongoDB user for the `score-agent` database, then `.\deploy.ps1`
      (asks the MongoDB URI and the Anthropic key, stores them in Secret Manager); budget alert on GCP
      and monthly spend limit in the Claude Console
- [ ] score-agent: `./mvnw verify`, then ask "Who is first in game 1?" (Cloud Run score-manager by default)
- [ ] Switch the chat model to the non-thinking `hf.co/unsloth/Qwen3-4B-Instruct-2507-GGUF:Q4_K_M`
      (the Hugging Face Qwen3 GGUF ignores `think: false`); check `ollama show` lists `tools`
- [ ] Safety net in `ChatService`: strip anything up to `</think>` from answers, with a test
- [ ] Write `docs/adr/0001-local-model.md` (VRAM budget, Hugging Face, thinking issue)
- [ ] Skills `setup-local-model/SKILL.md` and `new-tool/SKILL.md`
- [ ] Fix the remaining known issue in `AGENTS.md` (OTLP export on without credentials)

## Open questions

- A short cache for `GET /scores`, if the 1 req/s rate limit makes answers slow?
- Expose score-agent's tools as an MCP server later (PLAN step 8)?
