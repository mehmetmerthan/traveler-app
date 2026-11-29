package com.gezgin.testsupport;

import com.gezgin.notification.PushExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Runs push deliveries on their own threads (like production) and lets a test wait until every started delivery has
 * finished, without sleeping: {@link #awaitIdle()} blocks on a monitor that each finishing delivery notifies.
 */
@Component
@Primary
@Profile("probe")
public class TrackingPushExecutor implements PushExecutor {

    private final AtomicInteger pending = new AtomicInteger();
    private final Object monitor = new Object();

    @Override
    public void execute(Runnable task) {
        pending.incrementAndGet();
        Thread.ofVirtual().start(() -> {
            try {
                task.run();
            } finally {
                synchronized (monitor) {
                    pending.decrementAndGet();
                    monitor.notifyAll();
                }
            }
        });
    }

    /** Waits until no delivery is running; fails after 30 seconds. */
    public void awaitIdle() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        synchronized (monitor) {
            while (pending.get() > 0) {
                long left = deadline - System.nanoTime();
                if (left <= 0) {
                    throw new AssertionError("push deliveries did not finish");
                }
                try {
                    TimeUnit.NANOSECONDS.timedWait(monitor, left);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
            }
        }
    }
}
