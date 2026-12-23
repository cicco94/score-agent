package com.nextnstream.score_agent.metrics;

import io.micrometer.core.instrument.Clock;
import io.micrometer.registry.otlp.OtlpConfig;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import java.time.Duration;

/** Replaces Spring Boot's OTLP registry, which pushes on a timer, with one that pushes during requests. */
@Configuration
@ConditionalOnBooleanProperty("management.otlp.metrics.export.enabled")
public class MetricsConfig {

    /** Longest delay a push can add to a request, e.g. when Grafana Cloud does not answer. */
    private static final Duration MAX_WAIT = Duration.ofSeconds(2);

    @Bean
    public RequestDrivenOtlpMeterRegistry otlpMeterRegistry(OtlpConfig config, Clock clock) {
        return new RequestDrivenOtlpMeterRegistry(config, clock, MAX_WAIT);
    }

    @Bean
    public FilterRegistrationBean<MetricsPublishFilter> metricsPublishFilter(RequestDrivenOtlpMeterRegistry registry) {
        var registration = new FilterRegistrationBean<>(new MetricsPublishFilter(registry));
        // outside webMvcObservationFilter (HIGHEST_PRECEDENCE + 1), which records http.server.requests
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
