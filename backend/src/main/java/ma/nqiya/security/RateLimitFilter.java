package ma.nqiya.security;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ma.nqiya.security.RateLimiter.Rule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Per-client-IP limits, applied before authentication so that floods of bad tokens are throttled too.
 * The client IP comes from {@code X-Forwarded-For}, which nginx overwrites with the real peer address.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private record Limit(String method, Pattern path, Rule rule) {

        boolean matches(HttpServletRequest request) {
            return (method == null || method.equals(request.getMethod()))
                    && path.matcher(request.getRequestURI()).matches();
        }
    }

    private static final List<Limit> LIMITS = List.of(
            // email bombing / SMTP cost
            new Limit("POST", Pattern.compile("/api/auth/request-code"),
                    new Rule("request-code", 10, Duration.ofMinutes(15))),
            // brute force of the 6-digit codes across many emails
            new Limit("POST", Pattern.compile("/api/auth/verify"),
                    new Rule("verify", 20, Duration.ofMinutes(15))),
            new Limit("POST", Pattern.compile("/api/auth/(refresh|logout)"),
                    new Rule("refresh", 30, Duration.ofMinutes(1))),
            // every upload is a paid AI call
            new Limit("POST", Pattern.compile("/api/spots/(analyze|\\d+/finish)"),
                    new Rule("ai-upload", 30, Duration.ofHours(1))),
            new Limit(null, Pattern.compile("/api/.*"),
                    new Rule("api", 300, Duration.ofMinutes(1))));

    private final RateLimiter limiter;

    public RateLimitFilter(RateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String ip = request.getRemoteAddr();
        for (Limit limit : LIMITS) {
            if (!limit.matches(request)) {
                continue;
            }
            long retryAfter = limiter.tryAcquire(limit.rule(), ip);
            if (retryAfter > 0) {
                log.warn("Rate limit '{}' hit by {} on {} {}", limit.rule().name(), ip, request.getMethod(),
                        request.getRequestURI());
                reject(response, retryAfter);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setStatus(429);
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("""
                {"type":"about:blank","title":"Too Many Requests","status":429,\
                "detail":"Too many requests, please wait a moment","code":"RATE_LIMITED"}""");
    }
}
