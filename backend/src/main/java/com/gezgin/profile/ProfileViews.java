package com.gezgin.profile;

import com.gezgin.identity.Payloads.AccountView;
import com.gezgin.media.PhotoView;
import com.gezgin.social.Visibility;
import java.util.UUID;

/** GraphQL output types of the profile contract (API_CONTRACT section 10, "Profile and settings"). */
public final class ProfileViews {

    private ProfileViews() {}

    /** {@code Province}. */
    public record ProvinceView(String code, String name, String artworkKey) {}

    /** {@code SocialLink}. */
    record SocialLinkView(SocialPlatform platform, String url) {}

    /**
     * {@code User}: the basic profile and the counts, which are visible whenever the user is (BR-12.7, "basic profile").
     * Content fields are not part of this record: they are resolved through {@code visibility}, the decision of the
     * single visibility policy, so a resolver can never answer for content the policy hides.
     */
    public record UserView(
            UUID id,
            String username,
            String firstName,
            String lastName,
            String bio,
            PhotoView avatar,
            PhotoView cover,
            boolean isPrivate,
            ProvinceView hometown,
            int followersCount,
            int followingCount,
            int uniquePlacesCount,
            int checkInsCount,
            int earnedBadgesCount,
            int totalPoints,
            Visibility visibility) {}

    /** {@code ProfilePayload}. */
    record ProfilePayload(UserView user, AccountView account) {}
}
