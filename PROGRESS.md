# PROGRESS.md

Where the project stands. Update it at the end of every work session.

**Current step:** 0 → 1

## Done

- [x] Spring Boot 4.2.1 project generated (Java 27, Spring AI 2.1.1, Ollama, MCP client,
      MongoDB Atlas vector store, OTLP metrics, springdoc)
- [x] Initial documentation: `AGENTS.md`, `CLAUDE.md`, `CLAUDE.local.md`, `README.md`,
      `PLAN.md`, `PROGRESS.md`, `CHANGELOG.md`

## Next

- [ ] Choose the local model (depends on available RAM/GPU) and write `docs/adr/0001-local-model.md`
- [ ] Fix the known issues in `AGENTS.md` (chat memory repository, OTLP config, Testcontainers,
      pinned image tags)
- [ ] Verify the app starts with `./mvnw spring-boot:run`
- [ ] First `POST /chat` endpoint against Ollama

## Open questions

- Extend score-manager with timestamps and history/games endpoints, or keep the agent limited to
  the current API?
- How to handle score-manager's 1 req/s rate limit from the MCP server (retry, cache, internal exemption)?
- Which model and quantization fit this machine?
