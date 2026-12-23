package com.nextnstream.score_agent.logging;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Logs one line per HTTP call (caller, request, response) and opens its {@link TraceContext}, so every log
 * written while serving the call carries the same {@code traceId}. The id is also returned in
 * {@code X-Trace-Id}. Same behaviour as score-manager's filter, except for the bodies.
 *
 * <p>Bodies hold what users write to the agent, so they are logged only with
 * {@code score-agent.http-log.bodies=true}. That setting buffers the response: keep it off for streamed
 * answers. Headers that carry credentials are never logged.</p>
 *
 * <p>Runs after ForwardedHeaderFilter, which sets the client address, and after the metrics filters.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class HttpLoggingFilter extends OncePerRequestFilter {

    static final String TRACE_ID_HEADER = "X-Trace-Id";
    static final int MAX_BODY = 2_000;

    private static final Logger log = LoggerFactory.getLogger(HttpLoggingFilter.class);
    private static final String TRACE_ATTRIBUTE = HttpLoggingFilter.class.getName() + ".trace";

    private final boolean logBodies;

    /**
     * @param logBodies whether to log request and response bodies ({@code score-agent.http-log.bodies})
     */
    public HttpLoggingFilter(@Value("${score-agent.http-log.bodies:false}") final boolean logBodies) {
        this.logBodies = logBodies;
    }

    /** The ERROR dispatch (error body of a 4xx/5xx) belongs to the same call: its logs need the traceId too. */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        TraceContext trace = trace(request);
        try (var _ = trace.open()) {
            if (request.getDispatcherType() == DispatcherType.ERROR) {
                chain.doFilter(request, response); // the call was already logged by the first dispatch
                return;
            }
            response.setHeader(TRACE_ID_HEADER, trace.traceId());
            if (logBodies && !isApiDocs(request)) {
                logCallWithBodies(request, response, chain);
            } else {
                logCall(request, response, chain);
            }
        }
    }

    private static void logCall(HttpServletRequest request, HttpServletResponse response,
                                FilterChain chain) throws ServletException, IOException {
        long start = System.nanoTime();
        Throwable failure = null;
        try {
            chain.doFilter(request, response);
        } catch (Throwable e) {
            failure = e;
            throw e;
        } finally {
            write(request, response, start, null, null, failure);
        }
    }

    private static void logCallWithBodies(HttpServletRequest request, HttpServletResponse response,
                                          FilterChain chain) throws ServletException, IOException {
        long start = System.nanoTime();
        var cachedRequest = new ContentCachingRequestWrapper(request, MAX_BODY + 1);
        var cachedResponse = new ContentCachingResponseWrapper(response);
        Throwable failure = null;
        try {
            chain.doFilter(cachedRequest, cachedResponse);
        } catch (Throwable e) {
            failure = e;
            throw e;
        } finally {
            write(request, cachedResponse, start,
                    body(cachedRequest.getContentAsByteArray()), body(cachedResponse.getContentAsByteArray()), failure);
            cachedResponse.copyBodyToResponse();
        }
    }

    private static void write(HttpServletRequest request, HttpServletResponse response, long start,
                              String requestBody, String responseBody, Throwable failure) {
        // when an exception escapes, the container sets the 500 only after the filters
        int status = failure != null ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
        long durationMs = (System.nanoTime() - start) / 1_000_000;
        String query = LogSanitizer.maskQuery(request.getQueryString());

        Map<String, Object> caller = new LinkedHashMap<>();
        put(caller, "ip", request.getRemoteAddr());
        put(caller, "userAgent", request.getHeader(HttpHeaders.USER_AGENT));
        put(caller, "origin", request.getHeader(HttpHeaders.ORIGIN));
        put(caller, "referer", LogSanitizer.maskQuery(request.getHeader(HttpHeaders.REFERER)));

        Map<String, Object> http = new LinkedHashMap<>();
        http.put("method", request.getMethod());
        http.put("path", request.getRequestURI());
        put(http, "query", query);
        put(http, "requestType", request.getContentType());
        if (request.getContentLengthLong() >= 0) {
            http.put("requestBytes", request.getContentLengthLong());
        }
        http.put("status", status);
        put(http, "responseType", response.getContentType());
        http.put("durationMs", durationMs);
        http.put("caller", caller);
        put(http, "requestBody", requestBody);
        put(http, "responseBody", responseBody);

        log.atLevel(failure != null ? Level.ERROR : Level.INFO)
                .setCause(failure)
                .addKeyValue("http", http)
                .log("{} {}{} -> {} in {} ms, caller={}{}{}", request.getMethod(), request.getRequestURI(),
                        query == null ? "" : "?" + query, status, durationMs, caller,
                        requestBody == null ? "" : ", request=" + requestBody,
                        responseBody == null ? "" : ", response=" + responseBody);
    }

    private static TraceContext trace(HttpServletRequest request) {
        if (request.getAttribute(TRACE_ATTRIBUTE) instanceof TraceContext known) {
            return known;
        }
        TraceContext trace = TraceContext.from(request.getHeader(TraceContext.TRACEPARENT),
                request.getHeader(TraceContext.CLOUD_TRACE_CONTEXT));
        request.setAttribute(TRACE_ATTRIBUTE, trace);
        return trace;
    }

    private static boolean isApiDocs(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/swagger-ui") || path.startsWith("/v3/api-docs");
    }

    /** Body as a single log-safe line, cut at {@link #MAX_BODY} bytes; null when empty. */
    private static String body(byte[] content) {
        if (content.length == 0) {
            return null;
        }
        String text = new String(content, 0, Math.min(content.length, MAX_BODY), StandardCharsets.UTF_8)
                .replaceAll("\\p{Cntrl}+", " ");
        return content.length > MAX_BODY ? text + "...(truncated)" : text;
    }

    private static void put(Map<String, Object> map, String key, String value) {
        if (value != null) {
            map.put(key, value);
        }
    }
}
