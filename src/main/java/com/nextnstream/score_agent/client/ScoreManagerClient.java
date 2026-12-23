package com.nextnstream.score_agent.client;

import com.nextnstream.score_agent.client.dto.Score;
import com.nextnstream.score_agent.logging.TracePropagationInterceptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * HTTP client of score-manager's REST API, used by the agent's tools.
 *
 * <p>score-manager accepts <b>one request per second per caller</b> and answers {@code 429} to the
 * others. All the agent's tool calls come from this single client, so two calls in a row would fail:
 * {@link Retryable} waits a little more than a second and tries again (Spring Framework 7, enabled by
 * {@code @EnableResilientMethods}).</p>
 *
 * <p>Every attempt carries the trace id of the current HTTP call ({@link TracePropagationInterceptor}).</p>
 */
@Component
public class ScoreManagerClient {
    private final RestClient restClient;

    /**
     * @param builders builder configured by Spring Boot when available, otherwise a plain one
     * @param baseUrl  score-manager's base URL ({@code score-agent.score-manager.base-url})
     */
    @Autowired
    public ScoreManagerClient(final ObjectProvider<RestClient.Builder> builders,
                              @Value("${score-agent.score-manager.base-url}") final String baseUrl) {
        this(builders.getIfAvailable(RestClient::builder), baseUrl);
    }

    /** Used by tests, to pass a builder bound to a mock server. */
    ScoreManagerClient(final RestClient.Builder builder, final String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl)
                .requestInterceptor(new TracePropagationInterceptor())
                .build();
    }

    /**
     * Calls {@code GET /scores}: the top 10 of a game, plus the player's best score as an 11th entry when
     * the player is not in the top 10.
     *
     * @param gameId   identifier of the game
     * @param username player whose best score must be included; empty for the top 10 only
     * @return 0 to 11 scores, highest first (the optional 11th is the player's best)
     */
    @Retryable(includes = HttpClientErrorException.TooManyRequests.class, maxRetries = 3, delay = 1100)
    public List<Score> getScores(final long gameId, final String username) {
        List<Score> scores = restClient.get()
                .uri(uri -> uri.path("/scores")
                        .queryParam("gameId", gameId)
                        .queryParam("username", username)
                        .build())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
        return scores == null ? List.of() : scores;
    }
}
