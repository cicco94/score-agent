package com.nextnstream.score_agent.metrics;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Pushes the metrics at the end of a request, before Cloud Run takes the CPU away.
 *
 * <p>It must wrap the filter that records {@code http.server.requests}, so that the push includes the
 * current request: see the order set in {@link MetricsConfig}.</p>
 */
public class MetricsPublishFilter extends OncePerRequestFilter {

    private final RequestDrivenOtlpMeterRegistry registry;

    public MetricsPublishFilter(RequestDrivenOtlpMeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } finally {
            registry.publishIfDue();
        }
    }
}
