package com.nextnstream.score_agent.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Limits how often a single caller can invoke the annotated controller method.
 *
 * <p>A caller is identified by its authenticated principal name or, if there is none,
 * by its remote IP address. Within the configured window only the first call is accepted;
 * further calls fail with {@code 429 Too Many Requests}. Enforced by
 * {@link com.nextnstream.score_agent.aspect.RateLimitAspect}. Same design as score-manager's.</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
    /** Length of the window, in seconds, during which a caller may make one request. */
    int seconds() default 1;
}
