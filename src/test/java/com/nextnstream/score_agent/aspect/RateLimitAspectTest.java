package com.nextnstream.score_agent.aspect;

import com.nextnstream.score_agent.annotation.RateLimit;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class RateLimitAspectTest {

    private RateLimitAspect aspect;
    private ProceedingJoinPoint joinPoint;
    private RateLimit tenSeconds;

    @BeforeEach
    void setUp() throws Throwable {
        aspect = new RateLimitAspect();

        Signature signature = mock(Signature.class);
        when(signature.toShortString()).thenReturn("ChatController.chat(..)");

        joinPoint = mock(ProceedingJoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.proceed()).thenReturn("result");

        tenSeconds = rateLimit(10);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void shouldAllowFirstRequest() throws Throwable {
        bindRequest("10.0.0.1", null);

        assertThat(aspect.rateLimit(joinPoint, tenSeconds)).isEqualTo("result");
        verify(joinPoint).proceed();
    }

    @Test
    void shouldRejectSecondRequestFromSameCallerInsideWindow() throws Throwable {
        bindRequest("10.0.0.1", null);
        aspect.rateLimit(joinPoint, tenSeconds);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> aspect.rateLimit(joinPoint, tenSeconds));
        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);

        verify(joinPoint, times(1)).proceed();
    }

    @Test
    void shouldAllowRequestsFromDifferentIpAddresses() throws Throwable {
        bindRequest("10.0.0.1", null);
        aspect.rateLimit(joinPoint, tenSeconds);

        bindRequest("10.0.0.2", null);
        aspect.rateLimit(joinPoint, tenSeconds);

        verify(joinPoint, times(2)).proceed();
    }

    @Test
    void shouldIdentifyAuthenticatedCallersByPrincipalName() throws Throwable {
        bindRequest("10.0.0.1", "alice");
        aspect.rateLimit(joinPoint, tenSeconds);

        // same IP, different user: allowed
        bindRequest("10.0.0.1", "bob");
        aspect.rateLimit(joinPoint, tenSeconds);

        // same user, different IP: rejected
        bindRequest("10.0.0.2", "alice");
        assertThatThrownBy(() -> aspect.rateLimit(joinPoint, tenSeconds))
                .isInstanceOf(ResponseStatusException.class);

        verify(joinPoint, times(2)).proceed();
    }

    @Test
    void shouldLimitEachMethodIndependently() throws Throwable {
        bindRequest("10.0.0.1", null);
        aspect.rateLimit(joinPoint, tenSeconds);

        Signature otherSignature = mock(Signature.class);
        when(otherSignature.toShortString()).thenReturn("OtherController.other(..)");
        ProceedingJoinPoint otherJoinPoint = mock(ProceedingJoinPoint.class);
        when(otherJoinPoint.getSignature()).thenReturn(otherSignature);

        aspect.rateLimit(otherJoinPoint, tenSeconds);

        verify(joinPoint).proceed();
        verify(otherJoinPoint).proceed();
    }

    @Test
    void shouldAllowRequestAgainOnceWindowHasElapsed() throws Throwable {
        RateLimit noWindow = rateLimit(0);
        bindRequest("10.0.0.1", null);

        aspect.rateLimit(joinPoint, noWindow);
        aspect.rateLimit(joinPoint, noWindow);

        verify(joinPoint, times(2)).proceed();
    }

    private static RateLimit rateLimit(final int seconds) {
        RateLimit rateLimit = mock(RateLimit.class);
        when(rateLimit.seconds()).thenReturn(seconds);
        return rateLimit;
    }

    private static void bindRequest(final String remoteAddr, final String principalName) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        if (principalName != null) {
            Principal principal = () -> principalName;
            request.setUserPrincipal(principal);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}
