package com.nextnstream.score_agent.client;

import com.nextnstream.score_agent.client.dto.Score;
import com.nextnstream.score_agent.logging.TraceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Tests the HTTP client against a mock score-manager. A small Spring context is needed because
 * {@code @Retryable} works through a proxy created by {@code @EnableResilientMethods}.
 */
@SpringJUnitConfig(ScoreManagerClientTest.Config.class)
class ScoreManagerClientTest {
    private static final String URL = "http://score-manager.test/scores?gameId=1&username=cicco94";

    @Autowired
    private ScoreManagerClient client;

    @Autowired
    private MockRestServiceServer server;

    @BeforeEach
    void resetServer() {
        server.reset();
    }

    @Test
    void shouldCallGetScoresAndReadTheJson() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        [{"gameId": 1, "username": "player1", "score": 100},
                         {"gameId": 1, "username": "cicco94", "score": 90}]
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.getScores(1L, "cicco94")).containsExactly(
                new Score(1L, "player1", 100L),
                new Score(1L, "cicco94", 90L));
        server.verify();
    }

    @Test
    void shouldRetryWhenTheRateLimitAnswers429() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(URL)).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(client.getScores(1L, "cicco94")).isEmpty();
        server.verify();
    }

    @Test
    void shouldGiveUpAfterThreeRetries() {
        server.expect(times(4), requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.getScores(1L, "cicco94"))
                .isInstanceOf(HttpClientErrorException.TooManyRequests.class);
        server.verify();
    }

    @Test
    void shouldNotRetryOtherErrors() {
        server.expect(times(1), requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> client.getScores(1L, "cicco94"))
                .isInstanceOf(HttpClientErrorException.BadRequest.class);
        server.verify();
    }

    @Test
    void shouldSendTheCurrentTraceInTraceparent() {
        String traceId = "2261ab395568909c8e829cf8d8249586";
        server.expect(requestTo(URL))
                .andExpect(header("traceparent", matchesPattern("00-" + traceId + "-[0-9a-f]{16}-01")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        try (var _ = new TraceContext(traceId, true).open()) {
            client.getScores(1L, "cicco94");
        }
        server.verify();
    }

    @Test
    void shouldSendAValidTraceparentOutsideAnHttpCall() {
        server.expect(requestTo(URL))
                .andExpect(header("traceparent", matchesPattern("00-(?!0{32})[0-9a-f]{32}-[0-9a-f]{16}-00")))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        client.getScores(1L, "cicco94");
        server.verify();
    }

    @Configuration
    @EnableResilientMethods
    static class Config {
        private final RestClient.Builder builder = RestClient.builder();

        @Bean
        MockRestServiceServer server() {
            return MockRestServiceServer.bindTo(builder).build();
        }

        @Bean
        ScoreManagerClient scoreManagerClient(MockRestServiceServer server) {
            return new ScoreManagerClient(builder, "http://score-manager.test");
        }
    }
}
