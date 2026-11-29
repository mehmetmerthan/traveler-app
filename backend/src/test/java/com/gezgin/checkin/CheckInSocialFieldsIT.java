package com.gezgin.checkin;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The Phase 4 fields of {@code CheckIn} (P4-01): the counts read the maintained columns and {@code viewerHasLiked} is false
 * while the viewer has no like (P4-03 maintains the counters and the likes: see the feed tests), so the check-in queries
 * of the current app keep working with the new fields.
 */
class CheckInSocialFieldsIT extends CheckInTestBase {

    private static final String FIELDS = "{ id likeCount commentCount viewerHasLiked }";

    @Test
    void theCountsComeFromTheColumnsAndTheViewerHasNotLikedYet() {
        TestUser author = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID checkIn = createOk(author, placeIstanbul());

        GraphQlResponse fresh = graphql("{ checkIn(id: \"%s\") %s }".formatted(checkIn, FIELDS), token(other));
        assertThat((Integer) fresh.path("$.data.checkIn.likeCount")).isZero();
        assertThat((Integer) fresh.path("$.data.checkIn.commentCount")).isZero();
        assertThat((Boolean) fresh.path("$.data.checkIn.viewerHasLiked")).isFalse();

        jdbc.update("UPDATE checkin SET like_count = 3, comment_count = 2 WHERE id = ?", checkIn);
        GraphQlResponse counted = graphql("{ checkIn(id: \"%s\") %s }".formatted(checkIn, FIELDS), token(other));
        assertThat((Integer) counted.path("$.data.checkIn.likeCount")).isEqualTo(3);
        assertThat((Integer) counted.path("$.data.checkIn.commentCount")).isEqualTo(2);

        GraphQlResponse journal = graphql(
                "{ userCheckIns(userId: \"%s\") { edges { node { likeCount commentCount viewerHasLiked } } } }"
                        .formatted(author.id()), token(other));
        assertThat((Integer) journal.path("$.data.userCheckIns.edges[0].node.likeCount")).isEqualTo(3);
    }

    @Test
    void theNewUserFieldsAreFalseForAStranger() {
        TestUser viewer = createSignedInUser();
        TestUser other = createSignedInUser();

        GraphQlResponse response = graphql("{ user(id: \"%s\") { followsViewer hasRequestedViewer } }"
                .formatted(other.id()), token(viewer));

        assertThat((Boolean) response.path("$.data.user.followsViewer")).isFalse();
        assertThat((Boolean) response.path("$.data.user.hasRequestedViewer")).isFalse();
    }
}
