package com.gezgin.testsupport;

import com.gezgin.feed.CheckInLiked;
import com.gezgin.feed.CheckInUnliked;
import com.gezgin.feed.CommentAdded;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * A stand-in for the notification listeners of P4-04: records the like and comment events published inside the
 * transactions of the feed module. Registered only in the {@code probe} profile; tests reset it before each test.
 */
@Component
@Profile("probe")
public class RecordingFeedEvents {

    public final List<CheckInLiked> liked = new CopyOnWriteArrayList<>();
    public final List<CheckInUnliked> unliked = new CopyOnWriteArrayList<>();
    public final List<CommentAdded> commented = new CopyOnWriteArrayList<>();

    @EventListener
    void liked(CheckInLiked event) {
        liked.add(event);
    }

    @EventListener
    void unliked(CheckInUnliked event) {
        unliked.add(event);
    }

    @EventListener
    void commented(CommentAdded event) {
        commented.add(event);
    }

    public void reset() {
        liked.clear();
        unliked.clear();
        commented.clear();
    }
}
