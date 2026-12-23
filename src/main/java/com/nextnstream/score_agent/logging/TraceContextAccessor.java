package com.nextnstream.score_agent.logging;

import io.micrometer.context.ThreadLocalAccessor;

/**
 * Lets Micrometer's context propagation carry the {@link TraceContext} to other threads: Reactor workers
 * (streamed answers run their tools there) and Spring's task executor. Registered by {@link TracingConfig}.
 */
public class TraceContextAccessor implements ThreadLocalAccessor<TraceContext> {

    static final String KEY = "score-agent.trace";

    @Override
    public Object key() {
        return KEY;
    }

    @Override
    public TraceContext getValue() {
        return TraceContext.current().orElse(null);
    }

    @Override
    public void setValue(final TraceContext value) {
        value.put();
    }

    @Override
    public void setValue() {
        TraceContext.clear();
    }
}
