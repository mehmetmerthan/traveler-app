package com.gezgin.common.ratelimit;

import com.gezgin.common.error.RateLimitedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * In-memory fixed-window rate limiter driven by the injected {@link Clock} (D-022). One window per
 * key; the first counted event opens it and it closes after the window length. State is per
 * instance and lost on restart: limits that must survive restarts are enforced from database rows.
 *
 * <p>Memory is bounded and partitioned. A key belongs to a <em>family</em>: the text before the
 * first {@code :} up to the first {@code -} (so {@code login-ip:1.2.3.4} and {@code login:ayse}
 * are both family {@code login}). Every family has its own capacity, so junk keys in one family
 * can never starve another. When a family is full, a {@link #hit} for a new key fails closed (rate
 * limited): failing open or evicting would let an attacker bypass the limits. Filling a family is
 * made expensive by the callers (per-address caps) and the root-field limit of GraphQL operations.
 * Expired windows are purged at most once per interval, and the first time a family fills up
 * (then at most once per interval) one warning is logged without any key.
 */
@Component
public final class RateLimiter {

    private static final Duration PURGE_INTERVAL = Duration.ofMinutes(1);
    private static final Logger LOG = LoggerFactory.getLogger(RateLimiter.class);

    private record Window(Instant end, int count) {}

    private static final class Family {
        final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
        volatile Instant lastWarning = Instant.MIN;
    }

    private final Clock clock;
    private final int maxKeysPerFamily;
    private final ConcurrentHashMap<String, Family> families = new ConcurrentHashMap<>();
    private volatile Instant nextPurge;

    @Autowired
    RateLimiter(Clock clock,
            @Value("${gezgin.rate-limit.max-keys-per-family:20000}") int maxKeysPerFamily) {
        this.clock = clock;
        this.maxKeysPerFamily = maxKeysPerFamily;
        this.nextPurge = clock.instant().plus(PURGE_INTERVAL);
    }

    static String familyOf(String key) {
        int colon = key.indexOf(':');
        String prefix = colon < 0 ? key : key.substring(0, colon);
        int dash = prefix.indexOf('-');
        return dash < 0 ? prefix : prefix.substring(0, dash);
    }

    /**
     * Counts one event for the key and fails when the key already had {@code max} events in the
     * current window. Counting happens before the guarded work, so concurrent callers cannot all pass.
     *
     * @throws RateLimitedException with the seconds until the window closes
     */
    public void hit(String key, int max, Duration window) {
        Instant now = clock.instant();
        purgeIfDue(now);
        String name = familyOf(key);
        Family family = families.computeIfAbsent(name, f -> new Family());
        long[] retryAfter = {0};
        family.windows.compute(key, (k, current) -> {
            if (current == null || !now.isBefore(current.end())) {
                if (current == null && family.windows.size() >= maxKeysPerFamily) {
                    retryAfter[0] = PURGE_INTERVAL.toSeconds();
                    return null;
                }
                return new Window(now.plus(window), 1);
            }
            if (current.count() >= max) {
                retryAfter[0] = secondsUntil(now, current.end());
                return current;
            }
            return new Window(current.end(), current.count() + 1);
        });
        if (retryAfter[0] > 0) {
            if (family.windows.size() >= maxKeysPerFamily) {
                warnOnce(name, family, now);
            }
            throw new RateLimitedException(retryAfter[0]);
        }
    }

    /** Takes back one counted event (for example a sign-in attempt that succeeded). */
    public void release(String key) {
        Family family = families.get(familyOf(key));
        if (family != null) {
            family.windows.computeIfPresent(key, (k, current) ->
                    current.count() <= 1 ? null : new Window(current.end(), current.count() - 1));
        }
    }

    /** Forgets the key (for example after a successful sign-in). */
    public void reset(String key) {
        Family family = families.get(familyOf(key));
        if (family != null) {
            family.windows.remove(key);
        }
    }

    /** Forgets every key. Tests use it between cases. */
    public void clear() {
        families.clear();
    }

    /** Number of tracked keys over all families (tests and diagnostics). */
    int size() {
        return families.values().stream().mapToInt(f -> f.windows.size()).sum();
    }

    /** Number of tracked keys in one family (tests and diagnostics). */
    int size(String family) {
        Family found = families.get(family);
        return found == null ? 0 : found.windows.size();
    }

    private static long secondsUntil(Instant now, Instant end) {
        long millis = Duration.between(now, end).toMillis();
        return Math.max(1, (millis + 999) / 1000);
    }

    private void warnOnce(String name, Family family, Instant now) {
        if (now.isBefore(family.lastWarning.plus(PURGE_INTERVAL))) {
            return;
        }
        family.lastWarning = now;
        LOG.warn("Rate limiter family '{}' is full ({} keys): new keys are rejected until windows expire",
                name, maxKeysPerFamily);
    }

    /** Removes expired windows, at most once per interval, so the cost is amortized. */
    private void purgeIfDue(Instant now) {
        if (now.isBefore(nextPurge)) {
            return;
        }
        synchronized (this) {
            if (now.isBefore(nextPurge)) {
                return;
            }
            nextPurge = now.plus(PURGE_INTERVAL);
            families.values().forEach(family ->
                    family.windows.entrySet().removeIf(entry -> !now.isBefore(entry.getValue().end())));
        }
    }
}
