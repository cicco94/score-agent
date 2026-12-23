package com.nextnstream.score_agent.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.pattern.ThrowableProxyConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLogFormatter;
import org.springframework.core.env.Environment;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Writes logs as the JSON lines Google Cloud Logging understands: severity, and the trace that links them to
 * the Cloud Run request log. Enabled by deploy.ps1 with {@code LOGGING_STRUCTURED_FORMAT_CONSOLE}; elsewhere
 * logs stay plain text. Same format as score-manager, so one filter finds the logs of both services.
 */
public class CloudLoggingFormatter implements StructuredLogFormatter<ILoggingEvent> {

    private final String projectId;
    private final ThrowableProxyConverter stackTraces = new ThrowableProxyConverter();
    private final JsonWriter<Map<String, Object>> writer = JsonWriter.<Map<String, Object>>standard().withNewLineAtEnd();

    public CloudLoggingFormatter(Environment environment) {
        this.projectId = environment.getProperty("score-agent.gcp-project", "");
        this.stackTraces.start();
    }

    @Override
    public String format(ILoggingEvent event) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("time", event.getInstant().toString());
        json.put("severity", severity(event.getLevel()));
        String message = event.getFormattedMessage();
        // Error Reporting looks for the stack trace in the message
        json.put("message", event.getThrowableProxy() == null ? message : message + "\n" + stackTraces.convert(event));
        json.put("logger", event.getLoggerName());
        json.put("thread", event.getThreadName());

        String traceId = event.getMDCPropertyMap().get(TraceContext.TRACE_ID);
        if (traceId != null) {
            json.put("traceId", traceId);
            if (!projectId.isEmpty()) {
                json.put("logging.googleapis.com/trace", "projects/" + projectId + "/traces/" + traceId);
                json.put("logging.googleapis.com/trace_sampled",
                        Boolean.parseBoolean(event.getMDCPropertyMap().get(TraceContext.TRACE_SAMPLED)));
            }
        }
        if (event.getKeyValuePairs() != null) {
            event.getKeyValuePairs().forEach(pair -> json.putIfAbsent(pair.key, pair.value));
        }
        return writer.writeToString(json);
    }

    private static String severity(Level level) {
        return switch (level.toInt()) {
            case Level.ERROR_INT -> "ERROR";
            case Level.WARN_INT -> "WARNING";
            case Level.INFO_INT -> "INFO";
            default -> "DEBUG";
        };
    }
}
