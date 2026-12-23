package com.nextnstream.score_agent.logging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;

class TraceContextTest {

    private static final String TRACE = "2261ab395568909c8e829cf8d8249586";
    private static final String PARENT = "36b1deada9e6dc01";

    @Test
    void shouldReadTraceparentBeforeTheGoogleHeader() {
        var trace = TraceContext.from("00-" + TRACE + "-" + PARENT + "-01", "a".repeat(32) + "/1;o=0");

        assertThat(trace).isEqualTo(new TraceContext(TRACE, true));
    }

    @Test
    void shouldReadTheGoogleHeader() {
        assertThat(TraceContext.from(null, TRACE + "/123;o=1")).isEqualTo(new TraceContext(TRACE, true));
        assertThat(TraceContext.from("bad", TRACE.toUpperCase())).isEqualTo(new TraceContext(TRACE, false));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "bad\nvalue",
            "ff-" + TRACE + "-" + PARENT + "-01",
            "00-00000000000000000000000000000000-" + PARENT + "-01",
            "00-" + TRACE + "-0000000000000000-01",
            "00-" + TRACE + "-" + PARENT})
    void shouldCreateATraceWhenTheHeaderIsInvalid(String traceparent) {
        assertThat(TraceContext.from(traceparent, null).traceId()).matches("[0-9a-f]{32}").isNotEqualTo(TRACE);
    }

    @Test
    void shouldWriteAValidTraceparentWithANewParentIdEachTime() {
        var trace = new TraceContext(TRACE, true);

        assertThat(trace.toTraceparent()).matches("00-" + TRACE + "-(?!0{16})[0-9a-f]{16}-01")
                .isNotEqualTo(trace.toTraceparent());
        assertThat(new TraceContext(TRACE, false).toTraceparent()).endsWith("-00");
    }

    @Test
    void shouldRestoreThePreviousTrace() {
        try (var _ = new TraceContext(TRACE, true).open()) {
            try (var _ = TraceContext.create().open()) {
                assertThat(MDC.get("traceId")).isNotEqualTo(TRACE);
            }
            assertThat(TraceContext.current()).contains(new TraceContext(TRACE, true));
        }
        assertThat(TraceContext.current()).isEmpty();
    }

    @Test
    void shouldMaskCredentialsInQueries() {
        assertThat(LogSanitizer.maskQuery("https://x.test/a?user=bob&access_token=abc&apiKey=def#top"))
                .isEqualTo("https://x.test/a?user=bob&access_token=***&apiKey=***#top");
        assertThat(LogSanitizer.maskQuery(null)).isNull();
    }
}
