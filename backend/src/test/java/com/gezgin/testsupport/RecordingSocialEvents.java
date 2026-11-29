package com.gezgin.testsupport;

import com.gezgin.social.FollowCreated;
import com.gezgin.social.FollowRequestAccepted;
import com.gezgin.social.FollowRequestCreated;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * A stand-in for the notification listeners of P4-04: records the social events published inside the follow
 * transactions. Registered only in the {@code probe} profile; tests reset it before each test.
 */
@Component
@Profile("probe")
public class RecordingSocialEvents {

    public final List<FollowCreated> follows = new CopyOnWriteArrayList<>();
    public final List<FollowRequestCreated> requests = new CopyOnWriteArrayList<>();
    public final List<FollowRequestAccepted> accepted = new CopyOnWriteArrayList<>();

    @EventListener
    void follow(FollowCreated event) {
        follows.add(event);
    }

    @EventListener
    void request(FollowRequestCreated event) {
        requests.add(event);
    }

    @EventListener
    void accepted(FollowRequestAccepted event) {
        accepted.add(event);
    }

    public void reset() {
        follows.clear();
        requests.clear();
        accepted.clear();
    }
}
