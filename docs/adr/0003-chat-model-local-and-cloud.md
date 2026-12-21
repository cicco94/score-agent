# 0003. Chat model: Ollama locally, Claude Haiku via API in the cloud

- Status: accepted
- Date: 2026-12-21

## Context

Locally the agent runs Qwen3 4B on Ollama, on the developer's RTX 3060 (6 GB VRAM): free, private and
good for learning. score-agent is going to be deployed on Cloud Run, where the same choice means:

- **Ollama on Cloud Run with a GPU** (NVIDIA L4): scale to zero, but roughly a dollar per hour while an
  instance is up, GPU quota to request, and cold starts of tens of seconds (container + loading the model);
- **Ollama on Cloud Run without a GPU**: cheap, but a 4B model on CPU takes tens of seconds per answer, and
  tool calling needs at least two model calls per question;
- **a model behind an API**, paid per token: for a personal project with few users, cents to a few euros
  per month, no GPU, no cold start, much better tool calling than a 4B model.

## Decision

- **Locally: Ollama** (unchanged). **In the cloud: Claude Haiku 5.5** (`claude-haiku-5-5`) through
  `spring-ai-starter-model-anthropic`. Haiku is the smallest and cheapest current Claude model, fast and
  reliable at following tool descriptions; a bigger model (Sonnet) is one property away.
- Both starters are on the classpath; `spring.ai.model.chat` picks one (`ollama` by default,
  `anthropic` in `application-cloud.yaml`, activated with `SPRING_PROFILES_ACTIVE=cloud`).
  `ChatClient`, tools, memory and prompt do not change.
- The API key comes from `ANTHROPIC_API_KEY`, set from Secret Manager on Cloud Run.
- `spring.ai.anthropic.chat.max-tokens: 1024` caps every answer.
- `POST /chat` is rate limited (`@RateLimit(seconds = 5)`, same aspect as score-manager): every message
  costs tokens, so the limit is also a spending cap.

Alternative considered: Gemini Flash on Vertex AI. Its advantages are on the GCP side (single bill, auth
with Cloud Run's service account, no API key to keep); rejected for now in favour of Claude's tool calling.

## Consequences

- Anthropic has no embedding model and Ollama does not run in the cloud: the cloud profile turns off
  embeddings and the vector store (`spring.ai.model.embedding: none`, `spring.ai.vectorstore.type: none`).
  RAG (PLAN step 3) must choose a cloud embedding provider; changing it later means re-indexing.
- Answers differ between local and cloud (different models): prompts must be checked with both.
- The rate limiter keeps its state in memory: limits are per instance and reset on restart. Enough for one
  small Cloud Run service; a shared store (e.g. MongoDB, Redis) would be needed for several instances.
- Before going public: a budget alert on Google Cloud and a spending limit in the Anthropic console.
