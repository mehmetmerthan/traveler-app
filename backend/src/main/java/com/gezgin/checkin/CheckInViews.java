package com.gezgin.checkin;

import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.media.PhotoView;
import com.gezgin.place.PlaceViews.PlaceView;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * GraphQL output types of the check-in contract (API_CONTRACT section 10, "Places and check-ins"). They are public
 * because the gamification module resolves the reward lists of {@link CheckInResultView} (Phase 5). None of them carries
 * the device position (BR-3.11).
 */
public final class CheckInViews {

    private CheckInViews() {}

    /** {@code CheckIn}, as the viewer may see it. */
    public record CheckInView(
            UUID id,
            UserView author,
            PlaceView place,
            String caption,
            List<PhotoView> photos,
            Instant createdAt,
            Instant editedAt,
            boolean viewerCanEdit,
            boolean viewerCanDelete,
            int likeCount,
            int commentCount,
            boolean viewerHasLiked) {}

    /** {@code CheckInEdge}. */
    public record CheckInEdgeView(String cursor, CheckInView node) {}

    /** {@code CheckInConnection}. */
    public record CheckInConnectionView(List<CheckInEdgeView> edges, PageInfoView pageInfo) {}

    /** {@code CheckInRules}. */
    public record CheckInRulesView(int maxPhotos, int captionMaxLength, int maxUploadBytes) {}

    /** {@code PointsBreakdown}. */
    public record PointsBreakdownView(List<PointLine> lines, int total) {}

    /**
     * {@code CheckInResult}. {@code awards} is not a schema field: it is what the points and the three reward lists are
     * resolved from (see {@link CheckInAwards}).
     */
    public record CheckInResultView(
            CheckInView checkIn,
            boolean isReplay,
            boolean scoringEligible,
            NonScoringReason nonScoringReason,
            CheckInAwards awards,
            UserView user) {}

    /** {@code UpdateCheckInPayload}. */
    public record UpdateCheckInPayloadView(CheckInView checkIn) {}

    /** {@code DeleteCheckInPayload}. */
    public record DeleteCheckInPayloadView(boolean success, UserView user) {}
}
