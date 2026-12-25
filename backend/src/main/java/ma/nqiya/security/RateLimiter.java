package ma.nqiya.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * In-memory fixed-window counters. Good enough for a single backend instance; with several instances, move the
 * counters to a shared store (Redis) or rely on the per-IP limits in nginx.
 */
@Component
public class RateLimiter {

    public record Rule(String name, int limit, Duration window) {
    }

    private record Window(Instant start, Duration length, int count) {

        boolean expired(Instant now) {
            return !now.isBefore(start.plus(length));
        }
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    @Autowired
    public RateLimiter() {
        this(Clock.systemUTC());
    }

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Counts one hit for {@code key} under {@code rule}.
     *
     * @return 0 when allowed, otherwise the number of seconds until the window resets
     */
    public long tryAcquire(Rule rule, String key) {
        Instant now = clock.instant();
        Window w = windows.compute(rule.name() + '|' + key, (k, current) ->
                current == null || current.expired(now)
                        ? new Window(now, rule.window(), 1)
                        : new Window(current.start(), current.length(), current.count() + 1));
        if (w.count() <= rule.limit()) {
            return 0;
        }
        return Math.max(1, Duration.between(now, w.start().plus(w.length())).toSeconds());
    }

    @Scheduled(fixedDelay = 60_000)
    void evictExpired() {
        Instant now = clock.instant();
        windows.values().removeIf(w -> w.expired(now));
    }

    int size() {
        return windows.size();
    }
}
