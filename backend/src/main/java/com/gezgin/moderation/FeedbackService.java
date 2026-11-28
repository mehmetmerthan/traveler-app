package com.gezgin.moderation;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.error.ValidationFailedException.FieldViolation;
import com.gezgin.common.ratelimit.RateLimiter;
import com.gezgin.common.web.ClientRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Feedback from Settings (BR-20.5): stored with user, text, app version and time; readable by admins in Phase 6. */
@Service
class FeedbackService {

    static final int MAX_TEXT = 2000;
    static final int MAX_VERSION = 32;
    private static final Duration WINDOW = Duration.ofHours(1);

    private final JdbcClient jdbc;
    private final RateLimiter limiter;
    private final FeedbackProperties properties;
    private final Clock clock;

    FeedbackService(JdbcClient jdbc, RateLimiter limiter, FeedbackProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.limiter = limiter;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @throws com.gezgin.common.error.RateLimitedException when the address or the user sent too much (the
     *     address is counted first)
     * @throws ValidationFailedException for text outside 1 to 2000 characters or a version outside 1 to 32
     */
    @Transactional
    void send(UUID userId, String text, String appVersion) {
        ClientRequest.address().ifPresent(address ->
                limiter.hit("feedback-ip:" + address, properties.perAddressPerHour(), WINDOW));
        limiter.hit("feedback-user:" + userId, properties.perUserPerHour(), WINDOW);
        String body = text == null ? "" : text.strip();
        String version = appVersion == null ? "" : appVersion.strip();
        List<FieldViolation> violations = new ArrayList<>();
        check("text", body, MAX_TEXT, violations);
        check("appVersion", version, MAX_VERSION, violations);
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
        jdbc.sql("""
                INSERT INTO feedback (id, user_id, body, app_version, created_at)
                VALUES (:id, :user, :body, :version, :now)
                """)
                .param("id", UUID.randomUUID()).param("user", userId).param("body", body).param("version", version)
                .param("now", OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)).update();
    }

    private static void check(String field, String value, int max, List<FieldViolation> violations) {
        if (value.isEmpty()) {
            violations.add(new FieldViolation(field, "NotBlank"));
        } else if (value.codePointCount(0, value.length()) > max || value.indexOf(0) >= 0) {
            violations.add(new FieldViolation(field, "Size"));
        }
    }

    /** Deletes the feedback of the user (account deletion). */
    void erase(UUID userId) {
        jdbc.sql("DELETE FROM feedback WHERE user_id = :user").param("user", userId).update();
    }
}
