package com.gezgin.common.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.common.error.ValidationFailedException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The opaque cursor of the time-ordered lists: round trip and every kind of malformed input (API_CONTRACT section 4). */
class TimeIdCursorTest {

    private static String encoded(String raw) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static void assertMalformed(String cursor) {
        assertThatThrownBy(() -> TimeIdCursor.decode(cursor)).isInstanceOf(ValidationFailedException.class);
    }

    @Test
    void aCursorRoundTripsWithMicrosecondPrecision() {
        UUID id = UUID.randomUUID();
        Instant time = Instant.parse("2026-11-29T10:15:30.123456Z");

        TimeIdCursor decoded = TimeIdCursor.decode(TimeIdCursor.of(time, id).encode());

        assertThat(decoded.id()).isEqualTo(id);
        assertThat(decoded.time()).isEqualTo(time);
    }

    @Test
    void noCursorMeansFromTheStart() {
        assertThat(TimeIdCursor.decode(null)).isNull();
        assertThat(TimeIdCursor.decode("")).isNull();
    }

    @Test
    void aWrongVersionIsMalformed() {
        assertMalformed(encoded("c1|1000|" + UUID.randomUUID()));
    }

    @Test
    void aBadUuidOrBadNumberOrBadShapeIsMalformed() {
        assertMalformed(encoded("t1|1000|not-a-uuid"));
        assertMalformed(encoded("t1|abc|" + UUID.randomUUID()));
        assertMalformed(encoded("t1|1000"));
        assertMalformed(encoded("t1|1000|" + UUID.randomUUID() + "|x"));
        assertMalformed("not base64 !!");
    }

    @Test
    void microsecondsOutsideYears1970To9999AreMalformed() {
        UUID id = UUID.randomUUID();
        assertMalformed(encoded("t1|-1|" + id));
        assertMalformed(encoded("t1|253402300800000000|" + id));
        assertMalformed(encoded("t1|" + Long.MAX_VALUE + "|" + id));
        assertThat(TimeIdCursor.decode(encoded("t1|0|" + id)).micros()).isZero();
        assertThat(TimeIdCursor.decode(encoded("t1|253402300799999999|" + id)).micros()).isEqualTo(253_402_300_799_999_999L);
    }
}
