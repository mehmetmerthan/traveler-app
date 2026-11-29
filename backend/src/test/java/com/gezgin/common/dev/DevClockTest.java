package com.gezgin.common.dev;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** The development clock: the system clock plus an offset, and its existence only in the {@code dev} profile. */
class DevClockTest {

    private static final Instant BASE = Instant.parse("2026-01-15T10:00:00Z");

    @Test
    void withoutAnOffsetItIsTheSystemClock() {
        DevClock clock = new DevClock(Clock.fixed(BASE, ZoneOffset.UTC));

        assertThat(clock.instant()).isEqualTo(BASE);
        assertThat(clock.offset()).isZero();
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
        assertThat(clock.withZone(ZoneOffset.ofHours(3))).isSameAs(clock);
    }

    @Test
    void anOffsetMovesTheClockForwardAndBack() {
        DevClock clock = new DevClock(Clock.fixed(BASE, ZoneOffset.UTC));

        clock.setOffset(Duration.ofDays(35));
        assertThat(clock.instant()).isEqualTo(BASE.plus(Duration.ofDays(35)));
        assertThat(clock.realInstant()).isEqualTo(BASE);

        clock.setOffset(Duration.ofHours(-2));
        assertThat(clock.instant()).isEqualTo(BASE.minus(Duration.ofHours(2)));
    }

    @Test
    void settingAnInstantComputesTheOffsetAndResetRestoresTheSystemTime() {
        DevClock clock = new DevClock(Clock.fixed(BASE, ZoneOffset.UTC));
        Instant target = Instant.parse("2026-02-01T00:10:00Z");

        clock.setInstant(target);
        assertThat(clock.instant()).isEqualTo(target);
        assertThat(clock.offset()).isEqualTo(Duration.between(BASE, target));

        clock.reset();
        assertThat(clock.instant()).isEqualTo(BASE);
    }

    @Test
    void theBeansExistOnlyInTheDevProfile() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withUserConfiguration(DevClockConfig.class, DevClockController.class);

        runner.run(context -> {
            assertThat(context).doesNotHaveBean(DevClock.class);
            assertThat(context).doesNotHaveBean(DevClockController.class);
        });
        runner.withPropertyValues("spring.profiles.active=prod").run(context -> {
            assertThat(context).doesNotHaveBean(DevClock.class);
            assertThat(context).doesNotHaveBean(DevClockController.class);
        });
        runner.withPropertyValues("spring.profiles.active=dev").run(context -> {
            assertThat(context).hasSingleBean(DevClock.class);
            assertThat(context.getBean(Clock.class)).isSameAs(context.getBean(DevClock.class));
            assertThat(context).hasSingleBean(DevClockController.class);
        });
    }
}
