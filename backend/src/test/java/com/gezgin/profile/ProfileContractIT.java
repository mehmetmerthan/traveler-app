package com.gezgin.profile;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The profile, settings and static page contract (P2-04, API_CONTRACT section 10): which
 * operations are public, that every new operation is mapped and answers NOT_IMPLEMENTED for an
 * authenticated caller until P2-05 implements it, and that anonymous callers never reach a resolver.
 * P2-05 replaces the NOT_IMPLEMENTED expectations with behaviour tests.
 */
class ProfileContractIT extends IntegrationTestBase {

    private static final String USER_FIELDS = """
            id username firstName lastName bio avatar { id url thumbnailUrl width height }
            cover { id url thumbnailUrl width height } isPrivate hometown { code name artworkKey }
            followersCount followingCount uniquePlacesCount checkInsCount earnedBadgesCount totalPoints
            socialLinks { platform url } viewerRelationship isContentHidden""";

    private static final String PROFILE_PAYLOAD = "{ user { " + USER_FIELDS + " } account { id username language } }";

    /** Every new operation that needs a token, with a schema-valid document. */
    static Stream<Arguments> authenticatedOperations() {
        return Stream.of(
                Arguments.of("user by id",
                        "{ user(id: \"3f2c1b9e-5d44-4c63-9f1a-0a1b2c3d4e5f\") { " + USER_FIELDS + " } }"),
                Arguments.of("user by username", "{ user(username: \"someone\") { " + USER_FIELDS + " } }"),
                Arguments.of("provinces", "{ provinces { code name artworkKey } }"),
                Arguments.of("notificationPreferences", "{ notificationPreferences { type pushEnabled } }"),
                Arguments.of("Account.profile", "{ me { profile { id } } }"),
                Arguments.of("updateProfile", """
                        mutation { updateProfile(input: { firstName: "Ada", lastName: "Y", username: "ada_y",
                          bio: "Hi", avatarMediaId: "3f2c1b9e-5d44-4c63-9f1a-0a1b2c3d4e5f", clearCover: true })
                          %s }""".formatted(PROFILE_PAYLOAD)),
                Arguments.of("setProfilePrivacy",
                        "mutation { setProfilePrivacy(input: { isPrivate: true }) %s }".formatted(PROFILE_PAYLOAD)),
                Arguments.of("setHometown",
                        "mutation { setHometown(input: { provinceCode: \"06\" }) %s }".formatted(PROFILE_PAYLOAD)),
                Arguments.of("setSocialLinks", """
                        mutation { setSocialLinks(input: { links: [{ platform: INSTAGRAM,
                          url: "https://instagram.com/ada" }] }) %s }""".formatted(PROFILE_PAYLOAD)),
                Arguments.of("setLanguage",
                        "mutation { setLanguage(input: { language: EN }) %s }".formatted(PROFILE_PAYLOAD)),
                Arguments.of("updateNotificationPreference", """
                        mutation { updateNotificationPreference(input: { type: BADGE_EARNED, pushEnabled: false })
                          { preferences { type pushEnabled } } }"""),
                Arguments.of("sendFeedback",
                        "mutation { sendFeedback(input: { text: \"Nice app\", appVersion: \"1.0.0\" }) { success } }"));
    }

    static Stream<String> slugs() {
        return Stream.of("HELP", "PRIVACY_POLICY", "TERMS_OF_USE");
    }

    @ParameterizedTest(name = "{0} requires a token")
    @MethodSource("authenticatedOperations")
    void authenticatedOperationRejectsAnonymousCallers(String name, String document) {
        GraphQlResponse response = graphql(document);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @ParameterizedTest(name = "{0} is mapped and not implemented yet")
    @MethodSource("authenticatedOperations")
    void authenticatedOperationIsMappedAndNotImplemented(String name, String document) {
        TestUser user = createSignedInUser();

        GraphQlResponse response = graphql(document, user.accessToken());

        assertThat(response.status()).isEqualTo(200);
        // A schema or binding problem would answer VALIDATION_FAILED or INTERNAL_ERROR instead.
        assertThat(response.errorCode()).isEqualTo("NOT_IMPLEMENTED");
    }

    @ParameterizedTest(name = "staticPage {0} is public")
    @MethodSource("slugs")
    void staticPageIsPublicAndMapped(String slug) {
        GraphQlResponse response = graphql("{ staticPage(slug: %s) { slug title body updatedAt } }".formatted(slug));

        assertThat(response.status()).isEqualTo(200);
        // Reaching the resolver anonymously proves the operation is public.
        assertThat(response.errorCode()).isEqualTo("NOT_IMPLEMENTED");
    }

    @Test
    void staticPageRejectsAnUnknownSlug() {
        GraphQlResponse response = graphql("{ staticPage(slug: IMPRINT) { slug } }");

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void everyNotificationTypeAndSocialPlatformIsAcceptedBySchema() {
        TestUser user = createSignedInUser();

        for (String type : new String[] {"NEW_FOLLOWER", "FOLLOW_REQUEST", "FOLLOW_REQUEST_ACCEPTED", "CHECKIN_LIKED",
            "CHECKIN_COMMENTED", "BADGE_EARNED", "CHALLENGE_COMPLETED", "MONTHLY_CHAMPION"}) {
            String document = """
                    mutation { updateNotificationPreference(input: { type: %s, pushEnabled: true })
                      { preferences { type } } }""".formatted(type);
            assertThat(graphql(document, user.accessToken()).errorCode()).as(type).isEqualTo("NOT_IMPLEMENTED");
        }
        for (String platform : new String[] {"INSTAGRAM", "X", "FACEBOOK", "TIKTOK", "YOUTUBE", "LINKEDIN", "WEBSITE"}) {
            String document = """
                    mutation { setSocialLinks(input: { links: [{ platform: %s, url: "https://example.com" }] })
                      { user { id } } }""".formatted(platform);
            assertThat(graphql(document, user.accessToken()).errorCode()).as(platform).isEqualTo("NOT_IMPLEMENTED");
        }
    }
}
