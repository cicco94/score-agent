package com.nextnstream.score_agent.aspect;

import com.nextnstream.score_agent.annotation.RateLimit;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * AOP aspect that enforces {@link RateLimit} on controller methods.
 *
 * <p>Keeps, in memory, the timestamp of the last accepted request for every
 * {@code method + caller} pair. State is local to the JVM: it is lost on restart and
 * not shared between replicas. On Cloud Run the caller's IP comes from {@code X-Forwarded-For},
 * read thanks to {@code server.forward-headers-strategy: framework}.</p>
 */
@Aspect
@Component
public class RateLimitAspect {

    private final ConcurrentHashMap<String, Long> requests = new ConcurrentHashMap<>();

    /**
     * Lets the call through only if the caller made no accepted call to the same method within the window.
     *
     * @param joinPoint the intercepted controller method
     * @param rateLimit the annotation, with the window length
     * @return the method's result
     * @throws Throwable whatever the method throws, or a {@code 429} {@link ResponseStatusException}
     */
    @Around("@annotation(rateLimit)")
    public Object rateLimit(final ProceedingJoinPoint joinPoint, final RateLimit rateLimit) throws Throwable {
        var attributes = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = attributes.getRequest();

        String caller = request.getUserPrincipal() != null
                ? request.getUserPrincipal().getName()
                : request.getRemoteAddr();

        String key = joinPoint.getSignature().toShortString() + ":" + caller;

        long now = System.nanoTime();
        long interval = rateLimit.seconds() * 1_000_000_000L;

        AtomicBoolean allowed = new AtomicBoolean(false);

        requests.compute(key, (k, lastRequest) -> {
            if (lastRequest == null || now - lastRequest >= interval) {
                allowed.set(true);
                return now;
            }
            return lastRequest;
        });

        if (!allowed.get()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Try again later.");
        }

        return joinPoint.proceed();
    }
}
