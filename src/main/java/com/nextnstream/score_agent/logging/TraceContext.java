package com.nextnstream.score_agent.logging;

import org.slf4j.MDC;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Trace of the HTTP call being served, shared with score-manager. It lives in the MDC, so every log line
 * carries it; {@link TraceContextAccessor} copies it to other threads.
 *
 * @param traceId 32 lowercase hex characters, never all zeros
 * @param sampled the caller's sampling decision, forwarded unchanged
 */
public record TraceContext(String traceId, boolean sampled) {

    public static final String TRACEPARENT = "traceparent";
    public static final String CLOUD_TRACE_CONTEXT = "X-Cloud-Trace-Context";

    static final String TRACE_ID = "traceId";
    static final String TRACE_SAMPLED = "traceSampled";

    /** W3C Trace Context: version-traceId-parentId-flags; version ff and all-zero ids are invalid. */
    private static final Pattern W3C = Pattern.compile(
            "(?!ff)[0-9a-f]{2}-(?!0{32})([0-9a-f]{32})-(?!0{16})[0-9a-f]{16}-([0-9a-f]{2})(?:-.*)?");
    /** Google's older header: traceId/spanId;o=1. */
    private static final Pattern GOOGLE = Pattern.compile("(?!0{32})([0-9a-fA-F]{32})(?:/[^;]*)?(?:;o=(\\d+))?");

    /**
     * Reads the incoming trace, or creates a new one when both headers are missing or invalid.
     *
     * @param traceparent       W3C header, preferred; may be {@code null}
     * @param cloudTraceContext Google Cloud header; may be {@code null}
     * @return the trace of the call
     */
    public static TraceContext from(final String traceparent, final String cloudTraceContext) {
        if (traceparent != null) {
            Matcher w3c = W3C.matcher(traceparent.strip());
            if (w3c.matches()) {
                return new TraceContext(w3c.group(1), (Integer.parseInt(w3c.group(2), 16) & 1) == 1);
            }
        }
        if (cloudTraceContext != null) {
            Matcher google = GOOGLE.matcher(cloudTraceContext.strip());
            if (google.matches()) {
                return new TraceContext(google.group(1).toLowerCase(), "1".equals(google.group(2)));
            }
        }
        return create();
    }

    /** @return a new, not sampled trace */
    public static TraceContext create() {
        return new TraceContext(UUID.randomUUID().toString().replace("-", ""), false);
    }

    /** @return the trace of the current thread, if any */
    public static Optional<TraceContext> current() {
        return Optional.ofNullable(MDC.get(TRACE_ID))
                .map(id -> new TraceContext(id, Boolean.parseBoolean(MDC.get(TRACE_SAMPLED))));
    }

    /**
     * Makes this the trace of the current thread until the scope is closed, then restores the previous one.
     *
     * @return the scope to close
     */
    public Scope open() {
        TraceContext previous = current().orElse(null);
        put();
        return () -> {
            if (previous == null) {
                clear();
            } else {
                previous.put();
            }
        };
    }

    /** @return a {@code traceparent} value for one outgoing call: same trace id, new parent id */
    public String toTraceparent() {
        long parentId;
        do {
            parentId = ThreadLocalRandom.current().nextLong();
        } while (parentId == 0);
        return "00-%s-%016x-%s".formatted(traceId, parentId, sampled ? "01" : "00");
    }

    void put() {
        MDC.put(TRACE_ID, traceId);
        MDC.put(TRACE_SAMPLED, Boolean.toString(sampled));
    }

    static void clear() {
        MDC.remove(TRACE_ID);
        MDC.remove(TRACE_SAMPLED);
    }

    /** Closes without checked exceptions. */
    @FunctionalInterface
    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }
}
