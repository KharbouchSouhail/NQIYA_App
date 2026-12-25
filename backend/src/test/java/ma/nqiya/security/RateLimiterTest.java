package ma.nqiya.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import jakarta.servlet.FilterChain;
import ma.nqiya.security.RateLimiter.Rule;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimiterTest {

    private static final Rule RULE = new Rule("test", 3, Duration.ofMinutes(1));

    private Instant now = Instant.parse("2026-01-01T10:00:00Z");
    private final RateLimiter limiter = new RateLimiter(new Clock() {
        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    });

    @Test
    void allowsUpToTheLimitThenBlocksUntilTheWindowEnds() {
        assertThat(limiter.tryAcquire(RULE, "ip")).isZero();
        assertThat(limiter.tryAcquire(RULE, "ip")).isZero();
        assertThat(limiter.tryAcquire(RULE, "ip")).isZero();
        now = now.plusSeconds(20);
        assertThat(limiter.tryAcquire(RULE, "ip")).isEqualTo(40);

        now = now.plusSeconds(40);
        assertThat(limiter.tryAcquire(RULE, "ip")).isZero();
    }

    @Test
    void keysAreCountedSeparately() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire(RULE, "a");
        }
        assertThat(limiter.tryAcquire(RULE, "a")).isPositive();
        assertThat(limiter.tryAcquire(RULE, "b")).isZero();
    }

    @Test
    void expiredWindowsAreEvicted() {
        limiter.tryAcquire(RULE, "a");
        now = now.plus(Duration.ofMinutes(2));
        limiter.evictExpired();
        assertThat(limiter.size()).isZero();
    }

    @Test
    void filterAnswers429OnceTheLoginCodeLimitIsReached() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(limiter);
        MockHttpServletResponse last = null;
        for (int i = 0; i < 11; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/request-code");
            request.setRemoteAddr("203.0.113.7");
            last = new MockHttpServletResponse();
            FilterChain chain = new MockFilterChain();
            filter.doFilter(request, last, chain);
        }
        assertThat(last.getStatus()).isEqualTo(429);
        assertThat(last.getHeader("Retry-After")).isNotNull();
        assertThat(last.getContentAsString()).contains("RATE_LIMITED");

        MockHttpServletRequest other = new MockHttpServletRequest("POST", "/api/auth/request-code");
        other.setRemoteAddr("198.51.100.1");
        MockHttpServletResponse ok = new MockHttpServletResponse();
        filter.doFilter(other, ok, new MockFilterChain());
        assertThat(ok.getStatus()).isEqualTo(200);
    }
}
