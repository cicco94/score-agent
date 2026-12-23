package com.nextnstream.score_agent.metrics;

import io.micrometer.core.instrument.Clock;
import io.micrometer.registry.otlp.OtlpConfig;
import io.micrometer.registry.otlp.OtlpMeterRegistry;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * OTLP registry that pushes metrics only when {@link #publishIfDue()} is called, not on a timer.
 *
 * <p>With {@code --cpu-throttling} Cloud Run gives the container CPU only while it serves a request, so
 * Micrometer's background push stalls and fails with {@code HttpConnectTimeoutException}.
 * {@link MetricsPublishFilter} calls this registry during requests instead. Closing the registry
 * still pushes the last values, when the instance shuts down.</p>
 */
public class RequestDrivenOtlpMeterRegistry extends OtlpMeterRegistry {

    private final long intervalNanos;
    private final Duration maxWait;
    private final AtomicLong nextPublish = new AtomicLong(System.nanoTime());

    /**
     * @param config  OTLP settings; {@code step} is the minimum time between two pushes
     * @param clock   Micrometer clock
     * @param maxWait how long a request may be held while the push completes
     */
    public RequestDrivenOtlpMeterRegistry(OtlpConfig config, Clock clock, Duration maxWait) {
        super(config, clock);
        this.intervalNanos = config.step().toNanos();
        this.maxWait = maxWait;
    }

    /** Does nothing: no background timer. Called by the parent constructor. */
    @Override
    public void start(ThreadFactory threadFactory) {
        // pushes are triggered by publishIfDue()
    }

    /**
     * Pushes the metrics if at least one {@code step} has passed since the last push, and waits for the
     * result up to {@code maxWait}. The first call always pushes. Never throws.
     */
    public void publishIfDue() {
        long now = System.nanoTime();
        long due = nextPublish.get();
        if (now - due < 0 || !nextPublish.compareAndSet(due, now + intervalNanos)) {
            return;
        }
        // publish() logs its own failures; past maxWait the push goes on without holding the request
        CompletableFuture.runAsync(this::publish, task -> Thread.ofVirtual().name("metrics-push").start(task))
                .completeOnTimeout(null, maxWait.toMillis(), TimeUnit.MILLISECONDS)
                .exceptionally(error -> null)
                .join();
    }
}
