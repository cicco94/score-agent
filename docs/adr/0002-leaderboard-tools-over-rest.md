# 0002. Leaderboard tools in score-agent, over score-manager's REST API

- Status: accepted
- Date: 2026-12-21

## Context

The agent must answer questions about leaderboards ("who is first in game 1?", "how far is cicco94
from the top 10?"). A language model cannot read data by itself: it asks to call **tools**, which the
application runs and whose result goes back to the model.

score-manager already exposes the data through `GET /scores?gameId=&username=` (top 10, plus the
player's best score as an 11th entry when outside the top 10), used by the Angular micro-frontend.
Its endpoints are rate limited to **1 request per second per caller**.

## Options considered

1. **MCP server inside score-manager**, with tools calling its service layer directly. Reusable by any
   MCP agent and free from the rate limit, but it puts AI concerns (Spring AI, tool descriptions, an API
   key) into a plain REST service.
2. **Separate `score-mcp-server`** wrapping the REST API. Reusable, but one more service to build and deploy.
3. **`@Tool` methods inside score-agent** calling the REST API, like any other client of score-manager.

## Decision

Option 3. score-manager stays a plain REST API that knows nothing about AI; everything the agent needs
lives in score-agent:

- `client/ScoreManagerClient`: `RestClient` for `GET /scores`; base URL from `SCORE_MANAGER_URL`
  (default: the Cloud Run deployment).
- `tools/LeaderboardTools`: one read-only tool, `get_leaderboard(gameId, username?)`, registered on the
  `ChatClient` with `defaultTools`. It adds the **rank** of every entry and the player's position
  (in the top 10 or not, points needed), because a 4B model often miscounts list items.
- Rate limit: `@Retryable` (Spring Framework 7, `@EnableResilientMethods`) retries on `429` after 1.1 s,
  up to 3 times. No extra dependency.

## Consequences

- No change to score-manager; the agent is just one more client of its public API.
- The tools cannot be reused by other agents. MCP can come back later by exposing score-agent's own
  tools as an MCP server (Spring AI supports it) without touching score-manager.
- The exact position of a player outside the top 10 is unknown: the API does not return it. The tool says
  "outside the top 10, N points needed" and the prompt forbids guessing a position.
- `username` is required by the API: for "top 10 only" the client sends an empty username.
- All agent traffic shares one rate-limit bucket: several tool calls in one answer take about a second
  each. Acceptable for a chat; a short cache can be added if it becomes a problem.
