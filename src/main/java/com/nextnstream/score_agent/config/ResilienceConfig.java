package com.nextnstream.score_agent.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/**
 * Turns on Spring Framework 7's {@code @Retryable} and {@code @ConcurrencyLimit} annotations, used by
 * {@code ScoreManagerClient} to retry when score-manager's rate limit answers {@code 429}.
 */
@Configuration
@EnableResilientMethods
public class ResilienceConfig {
}
