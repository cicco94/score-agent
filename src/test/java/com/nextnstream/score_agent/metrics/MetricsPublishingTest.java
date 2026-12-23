package com.nextnstream.score_agent.metrics;

import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.Clock;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.registry.otlp.OtlpConfig;
import io.micrometer.registry.otlp.OtlpMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.otlp.OtlpMetricsExportAutoConfiguration;
import org.springframework.boot.opentelemetry.autoconfigure.OpenTelemetrySdkAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

/** Metrics must be pushed by requests only: on Cloud Run there is no CPU between them. */
class MetricsPublishingTest {

    private final List<String> pushes = new CopyOnWriteArrayList<>();
    private volatile long serverDelayMs = 0;
    private HttpServer server;

    @BeforeEach
    void startReceiver() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            pushes.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
            try {
                Thread.sleep(serverDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopReceiver() {
        server.stop(0);
    }

    private String url() {
        return "http://localhost:" + server.getAddress().getPort() + "/v1/metrics";
    }

    private RequestDrivenOtlpMeterRegistry registry(Duration step, Duration maxWait) {
        OtlpConfig config = new OtlpConfig() {
            @Override
            public String get(String key) {
                return null;
            }

            @Override
            public String url() {
                return MetricsPublishingTest.this.url();
            }

            @Override
            public Duration step() {
                return step;
            }
        };
        var registry = new RequestDrivenOtlpMeterRegistry(config, Clock.SYSTEM, maxWait);
        registry.counter("warm.up").increment();
        return registry;
    }

    @Test
    void shouldNotPushWithoutRequests() throws Exception {
        registry(Duration.ofMillis(100), Duration.ofSeconds(5));

        Thread.sleep(500);

        assertThat(pushes).isEmpty();
    }

    @Test
    void shouldPushAtTheEndOfTheRequestIncludingItsOwnMetrics() throws Exception {
        var registry = registry(Duration.ofMinutes(5), Duration.ofSeconds(30));

        new MetricsPublishFilter(registry).doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
                (request, response) -> registry.counter("recorded.during.request").increment());

        assertThat(pushes).singleElement().asString().contains("recorded.during.request");
    }

    @Test
    void shouldPushOnlyOnceWithinAStep() {
        var registry = registry(Duration.ofMinutes(5), Duration.ofSeconds(30));

        registry.publishIfDue();
        registry.publishIfDue();

        assertThat(pushes).hasSize(1);
    }

    @Test
    void shouldPushAgainAfterAStep() throws Exception {
        var registry = registry(Duration.ofMillis(100), Duration.ofSeconds(30));

        registry.publishIfDue();
        Thread.sleep(150);
        registry.publishIfDue();

        assertThat(pushes).hasSize(2);
    }

    @Test
    void shouldNotHoldTheRequestWhenTheReceiverIsSlow() {
        serverDelayMs = 3_000;
        var registry = registry(Duration.ofMinutes(1), Duration.ofMillis(200));

        long start = System.nanoTime();
        registry.publishIfDue();

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void shouldPushLastValuesOnShutdown() {
        var registry = registry(Duration.ofMinutes(5), Duration.ofSeconds(30));

        registry.close();

        assertThat(pushes).hasSize(1);
    }

    @Test
    void shouldReplaceTheSpringBootRegistryOnlyWhenExportIsEnabled() {
        var runner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MetricsAutoConfiguration.class,
                        OpenTelemetrySdkAutoConfiguration.class, OtlpMetricsExportAutoConfiguration.class))
                .withUserConfiguration(MetricsConfig.class)
                .withPropertyValues("management.otlp.metrics.export.url=" + url());

        runner.withPropertyValues("management.otlp.metrics.export.enabled=true").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBeansOfType(OtlpMeterRegistry.class).values())
                    .singleElement().isInstanceOf(RequestDrivenOtlpMeterRegistry.class);
        });
        runner.withPropertyValues("management.otlp.metrics.export.enabled=false").run(context ->
                assertThat(context).hasNotFailed().doesNotHaveBean(MeterRegistry.class)
                        .doesNotHaveBean("metricsPublishFilter"));
    }
}
