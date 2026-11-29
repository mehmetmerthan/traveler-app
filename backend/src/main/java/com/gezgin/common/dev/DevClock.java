package com.gezgin.common.dev;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * The injected {@link Clock} of the {@code dev} profile: the system clock plus an adjustable offset (docs/ops/LOCAL_DEV.md,
 * "Development clock control"). With the offset at zero it is the system clock, so everything that uses the injected clock
 * (tokens, rate limits, the monthly close, the challenge instances, BR-1.8) follows a time jump together. It exists only in
 * the {@code dev} profile ({@link DevClockConfig}); every other profile has the plain UTC system clock of {@code TimeConfig}.
 */
public final class DevClock extends Clock {

    private final Clock system;
    private volatile Duration offset = Duration.ZERO;

    public DevClock(Clock system) {
        this.system = system;
    }

    /** The current offset over the system clock; negative when the clock was moved back. */
    public Duration offset() {
        return offset;
    }

    /** The system time, ignoring the offset. */
    public Instant realInstant() {
        return system.instant();
    }

    /** Sets the offset directly. */
    public void setOffset(Duration newOffset) {
        this.offset = newOffset;
    }

    /** Makes the clock report {@code target} now (it keeps running from there). */
    public void setInstant(Instant target) {
        this.offset = Duration.between(system.instant(), target);
    }

    /** Back to the system time. */
    public void reset() {
        this.offset = Duration.ZERO;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return system.instant().plus(offset);
    }
}
