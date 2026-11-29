package com.gezgin.testsupport;

import com.gezgin.checkin.CheckInCreated;
import com.gezgin.checkin.CheckInDeleted;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * A stand-in for the Phase 5 listeners: records the check-in events and lets a test act like a points listener (add awards
 * to the accumulator) or like a failing one. Registered only in the {@code probe} profile; tests reset it before each test.
 */
@Component
@Profile("probe")
public class RecordingCheckInEvents {

    public final List<CheckInCreated> created = new CopyOnWriteArrayList<>();
    public final List<CheckInDeleted> deleted = new CopyOnWriteArrayList<>();
    private volatile Consumer<CheckInCreated> onCreated = event -> { };

    @EventListener
    void created(CheckInCreated event) {
        created.add(event);
        onCreated.accept(event);
    }

    @EventListener
    void deleted(CheckInDeleted event) {
        deleted.add(event);
    }

    /** Runs {@code action} inside the check-in transaction for every created check-in. */
    public void whenCreated(Consumer<CheckInCreated> action) {
        this.onCreated = action;
    }

    public void reset() {
        created.clear();
        deleted.clear();
        onCreated = event -> { };
    }
}
