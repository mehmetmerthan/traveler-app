package com.gezgin.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.common.error.RateLimitedException;
import com.gezgin.support.MutableClock;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** D-022: the in-memory fixed-window limiter follows the injected clock. */
class RateLimiterTest {

    private static final Duration WINDOW = Duration.ofMinutes(10);

    private final MutableClock clock = new MutableClock();
    private RateLimiter limiter;

    @BeforeEach
    void setUp() {
        limiter = new RateLimiter(clock, 1000);
    }

    @Test
    void allowsUpToMaxEventsThenRejectsWithRetryAfter() {
        limiter.hit("k:a", 2, WINDOW);
        limiter.hit("k:a", 2, WINDOW);
        clock.advance(Duration.ofMinutes(4).plusSeconds(30));

        assertThatThrownBy(() -> limiter.hit("k:a", 2, WINDOW))
                .isInstanceOfSatisfying(RateLimitedException.class,
                        e -> assertThat(e.details()).containsEntry("retryAfterSeconds", 330L));
    }

    @Test
    void theWindowReopensAfterItsLength() {
        limiter.hit("k:a", 1, WINDOW);
        clock.advance(WINDOW);

        limiter.hit("k:a", 1, WINDOW);
    }

    @Test
    void keysAreIndependentAndResetForgetsAKey() {
        limiter.hit("k:a", 1, WINDOW);
        limiter.hit("k:b", 1, WINDOW);
        assertThatThrownBy(() -> limiter.hit("k:a", 1, WINDOW)).isInstanceOf(RateLimitedException.class);

        limiter.reset("k:a");

        limiter.hit("k:a", 1, WINDOW);
    }

    @Test
    void releaseGivesAnEventBackAndForgetsEmptyKeys() {
        limiter.hit("k:a", 1, WINDOW);
        assertThatThrownBy(() -> limiter.hit("k:a", 1, WINDOW)).isInstanceOf(RateLimitedException.class);

        limiter.release("k:a");

        limiter.hit("k:a", 1, WINDOW);
        limiter.release("k:a");
        limiter.release("k:never-seen");
        assertThat(limiter.size()).isZero();
    }

    @Test
    void keysBelongToAFamilyByTheirPrefix() {
        assertThat(RateLimiter.familyOf("login-ip:1.2.3.4")).isEqualTo("login");
        assertThat(RateLimiter.familyOf("login-account:abc")).isEqualTo("login");
        assertThat(RateLimiter.familyOf("login:ayse")).isEqualTo("login");
        assertThat(RateLimiter.familyOf("verify-ip:x")).isEqualTo("verify");
        assertThat(RateLimiter.familyOf("code-requests-ip:x")).isEqualTo("code");
        assertThat(RateLimiter.familyOf("cooldown:EMAIL_VERIFY:a@b.co")).isEqualTo("cooldown");
    }

    @Test
    void aFullFamilyFailsClosedForNewKeysAndNeverStarvesAnotherFamily() {
        RateLimiter small = new RateLimiter(clock, 3);
        for (int i = 0; i < 3; i++) {
            small.hit("verify:key" + i, 5, WINDOW);
        }

        assertThatThrownBy(() -> small.hit("verify:one-more", 5, WINDOW)).isInstanceOf(RateLimitedException.class);
        assertThat(small.size("verify")).isEqualTo(3);
        // Existing keys keep working while their family is full, and other families are untouched.
        small.hit("verify:key0", 5, WINDOW);
        small.hit("login:someone", 5, WINDOW);
        small.hit("register-ip:1.2.3.4", 5, WINDOW);
        assertThat(small.size("login")).isEqualTo(1);
    }

    @Test
    void expiredWindowsArePurgedPeriodicallyNotOnEveryCall() {
        for (int i = 0; i < 50; i++) {
            limiter.hit("k:key" + i, 5, Duration.ofSeconds(30));
        }
        clock.advance(Duration.ofSeconds(31));
        assertThat(limiter.size()).as("no purge before the interval").isEqualTo(50);

        clock.advance(Duration.ofMinutes(1));
        limiter.hit("k:fresh", 5, WINDOW);

        assertThat(limiter.size()).isEqualTo(1);
    }

    @Test
    void aFamilyFreedByThePurgeAcceptsNewKeysAgain() {
        RateLimiter small = new RateLimiter(clock, 2);
        small.hit("k:a", 5, Duration.ofSeconds(30));
        small.hit("k:b", 5, Duration.ofSeconds(30));
        assertThatThrownBy(() -> small.hit("k:c", 5, WINDOW)).isInstanceOf(RateLimitedException.class);

        clock.advance(Duration.ofMinutes(2));

        small.hit("k:c", 5, WINDOW);
    }

    @Test
    void retryAfterIsAtLeastOneSecond() {
        limiter.hit("k:a", 1, Duration.ofMillis(200));

        assertThatThrownBy(() -> limiter.hit("k:a", 1, Duration.ofMillis(200)))
                .isInstanceOfSatisfying(RateLimitedException.class,
                        e -> assertThat(e.details()).containsEntry("retryAfterSeconds", 1L));
    }
}
