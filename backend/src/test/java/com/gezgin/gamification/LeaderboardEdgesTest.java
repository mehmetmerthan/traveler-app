package com.gezgin.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.graphql.RankCursor;
import com.gezgin.gamification.LeaderboardRepository.Row;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** BR-10.5, BR-10.7: a row the policy drops takes no rank and never reaches the cursor. */
class LeaderboardEdgesTest {

    private static UserView user(UUID id) {
        return new UserView(id, "u", "A", "B", null, null, null, false, null, 0, 0, 0, 0, 0, 0, null);
    }

    private static Row row(UUID id, int points) {
        return new Row(id, points, Instant.parse("2026-01-15T10:00:00Z"));
    }

    @Test
    void aDroppedLastRowNeverReachesTheEndCursorAndTakesNoRank() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID hidden = UUID.randomUUID();

        LeaderboardService.Edges built = LeaderboardService.edges(List.of(row(a, 30), row(b, 20), row(hidden, 10)), 5,
                Map.of(a, user(a), b, user(b)), Set.of(), r -> null);

        assertThat(built.edges()).extracting(e -> e.node().rank()).containsExactly(5, 6);
        RankCursor end = RankCursor.decode(built.endCursor());
        assertThat(end.tie()).isEqualTo(b.toString());
        assertThat(end.rank()).isEqualTo(6);
        assertThat(end.key()).startsWith("20:");
        assertThat(built.endCursor()).isEqualTo(built.edges().get(1).cursor());
    }

    @Test
    void aDroppedRowInTheMiddleLeavesNoGapInTheRanks() {
        UUID a = UUID.randomUUID();
        UUID hidden = UUID.randomUUID();
        UUID c = UUID.randomUUID();

        LeaderboardService.Edges built = LeaderboardService.edges(List.of(row(a, 30), row(hidden, 20), row(c, 10)), 1,
                Map.of(a, user(a), c, user(c)), Set.of(), r -> null);

        assertThat(built.edges()).extracting(e -> e.node().rank()).containsExactly(1, 2);
    }

    @Test
    void aPageWhereEveryRowIsDroppedHasNoCursor() {
        UUID hidden = UUID.randomUUID();

        LeaderboardService.Edges built = LeaderboardService.edges(List.of(row(hidden, 10)), 1, Map.of(), Set.of(), r -> null);

        assertThat(built.edges()).isEmpty();
        assertThat(built.endCursor()).isNull();
    }
}
