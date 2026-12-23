package com.nextnstream.score_agent.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Lets browser frontends hosted on other domains (the NextNStream Angular apps) call {@code POST /chat}.
 *
 * <p>Allowed origins come from {@code score-agent.cors.allowed-origins} (comma-separated), the same list
 * as score-manager. Patterns such as {@code https://*.nextnstream.com} are accepted. On Cloud Run, override
 * the list with the {@code SCORE_AGENT_CORS_ALLOWED_ORIGINS} environment variable.</p>
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] allowedOrigins;

    /**
     * @param allowedOrigins origins (or origin patterns) allowed to call the API from a browser
     */
    public CorsConfig(@Value("${score-agent.cors.allowed-origins}") final String[] allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void addCorsMappings(final CorsRegistry registry) {
        registry.addMapping("/chat/**")
                .allowedOriginPatterns(allowedOrigins)
                .allowedMethods("POST")
                .allowedHeaders("Content-Type")
                .maxAge(3600);
    }
}
