package com.nextnstream.score_agent.logging;

import io.micrometer.context.ContextRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;

/**
 * Keeps the {@link TraceContext} when work moves to another thread. Reactor also needs
 * {@code spring.reactor.context-propagation: auto} (application.yaml).
 */
@Configuration
public class TracingConfig {

    /** Registers the accessor; registering it again only replaces it. */
    public TracingConfig() {
        ContextRegistry.getInstance().registerThreadLocalAccessor(new TraceContextAccessor());
    }

    /** @return decorator that Spring Boot applies to its task executor ({@code @Async} included) */
    @Bean
    ContextPropagatingTaskDecorator contextPropagatingTaskDecorator() {
        return new ContextPropagatingTaskDecorator();
    }
}
