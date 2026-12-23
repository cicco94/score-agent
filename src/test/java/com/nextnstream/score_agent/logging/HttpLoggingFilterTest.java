package com.nextnstream.score_agent.logging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The filter alone; {@link TracePropagationTest} runs it inside the application's request flow. */
@ExtendWith(OutputCaptureExtension.class)
class HttpLoggingFilterTest {

    private static final String TRACE = "2261ab395568909c8e829cf8d8249586";

    private static MockHttpServletRequest chatRequest() {
        var request = new MockHttpServletRequest("POST", "/chat");
        request.setContentType("application/json");
        request.setContent("{\"message\":\n\"my question\"}".getBytes(StandardCharsets.UTF_8));
        request.addHeader("traceparent", "00-" + TRACE + "-36b1deada9e6dc01-01");
        request.addHeader("User-Agent", "n8n");
        request.addHeader("Referer", "https://nextnstream.web.app/?access_token=referer-secret");
        request.addHeader("Authorization", "Bearer header-secret");
        request.addHeader("Cookie", "session=cookie-secret");
        request.setQueryString("lang=it&api_key=query-secret");
        return request;
    }

    @Test
    void shouldLogTheCallWithoutBodiesOrCredentials(CapturedOutput output) throws Exception {
        var response = new MockHttpServletResponse();
        String[] traceIdInChain = new String[1];

        new HttpLoggingFilter(false).doFilter(chatRequest(), response, (req, res) -> {
            traceIdInChain[0] = MDC.get("traceId");
            res.getWriter().write("my answer");
        });

        assertThat(traceIdInChain[0]).isEqualTo(TRACE);
        assertThat(MDC.get("traceId")).isNull();
        assertThat(response.getHeader("X-Trace-Id")).isEqualTo(TRACE);
        assertThat(response.getContentAsString()).isEqualTo("my answer");
        assertThat(output).contains("POST /chat?lang=it&api_key=*** -> 200", "ip=127.0.0.1", "userAgent=n8n",
                        "referer=https://nextnstream.web.app/?access_token=***")
                .doesNotContain("secret", "my question", "my answer");
    }

    @Test
    void shouldLogTruncatedBodiesWhenTurnedOn(CapturedOutput output) throws Exception {
        var response = new MockHttpServletResponse();
        String longAnswer = "x".repeat(5_000);

        new HttpLoggingFilter(true).doFilter(chatRequest(), response, (req, res) -> {
            req.getInputStream().readAllBytes();
            res.getWriter().write(longAnswer);
        });

        assertThat(response.getContentAsString()).isEqualTo(longAnswer);
        assertThat(output).contains("request={\"message\": \"my question\"}", "x".repeat(2_000) + "...(truncated)")
                .doesNotContain("x".repeat(2_001), "secret");
    }

    @Test
    void shouldLogUnhandledExceptionsAs500(CapturedOutput output) {
        assertThatThrownBy(() -> new HttpLoggingFilter(false).doFilter(chatRequest(), new MockHttpServletResponse(),
                (req, res) -> {
                    throw new IllegalStateException("model down");
                })).hasMessage("model down");

        assertThat(output).contains("-> 500", "model down");
        assertThat(MDC.get("traceId")).isNull();
    }
}
