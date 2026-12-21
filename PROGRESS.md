# PROGRESS.md

Where the project stands. Update it at the end of every work session.

**Current step:** 2. Tools (code written, to be verified); step 1 still has open items

## Done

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

## Next

- [ ] score-agent: `./mvnw verify`, then ask "Who is first in game 1?" (Cloud Run score-manager by default)
- [ ] Switch the chat model to the non-thinking `hf.co/unsloth/Qwen3-4B-Instruct-2507-GGUF:Q4_K_M`
      (the Hugging Face Qwen3 GGUF ignores `think: false`); check `ollama show` lists `tools`
- [ ] Safety net in `ChatService`: strip anything up to `</think>` from answers, with a test
- [ ] Write `docs/adr/0001-local-model.md` (VRAM budget, Hugging Face, thinking issue)
- [ ] Skills `setup-local-model/SKILL.md` and `new-tool/SKILL.md`
- [ ] Fix the remaining known issues in `AGENTS.md` (OTLP config, properties copied from score-manager)

## Open questions

- A short cache for `GET /scores`, if the 1 req/s rate limit makes answers slow?
- Expose score-agent's tools as an MCP server later (PLAN step 8)?
