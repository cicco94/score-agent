package com.nextnstream.score_agent.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sends the current trace in the W3C {@code traceparent} header and logs one line per call, retries included.
 * Outside an HTTP call it starts a new trace, so the header is always valid.
 *
 * <p>Add it only to clients of our own services: other hosts do not need our trace ids.</p>
 */
public class TracePropagationInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger log = LoggerFactory.getLogger(TracePropagationInterceptor.class);

    @Override
    public ClientHttpResponse intercept(final HttpRequest request, final byte[] body,
                                        final ClientHttpRequestExecution execution) throws IOException {
        TraceContext trace = TraceContext.current().orElseGet(TraceContext::create);
        try (var _ = trace.open()) {
            request.getHeaders().set(TraceContext.TRACEPARENT, trace.toTraceparent());
            long start = System.nanoTime();
            try {
                ClientHttpResponse response = execution.execute(request, body);
                write(request, start, response.getStatusCode().value(), null);
                return response;
            } catch (IOException | RuntimeException e) {
                write(request, start, null, e);
                throw e;
            }
        }
    }

    private static void write(final HttpRequest request, final long start, final Integer status,
                              final Exception failure) {
        long durationMs = (System.nanoTime() - start) / 1_000_000;
        String url = LogSanitizer.maskQuery(request.getURI().toString());

        Map<String, Object> call = new LinkedHashMap<>();
        call.put("method", request.getMethod().name());
        call.put("url", url);
        if (status != null) {
            call.put("status", status);
        }
        call.put("durationMs", durationMs);

        log.atLevel(failure == null ? Level.INFO : Level.WARN)
                .setCause(failure)
                .addKeyValue("httpClient", call)
                .log("Outgoing {} {} -> {} in {} ms", request.getMethod(), url,
                        failure == null ? status : "failed", durationMs);
    }
}
