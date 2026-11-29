package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.media.MediaStorage;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.ImageFixtures;
import com.gezgin.support.MediaTestBase;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * BR-16.11, D-049: deleting an account removes its media (rows and files), social links, notification preferences
 * and feedback, and nothing of other users.
 */
class AccountErasureIT extends IdentityTestBase {

    @Autowired
    MediaStorage storage;

    private String uploadAs(String token, byte[] content, int port) {
        MediaTestBase.Rest response = MediaTestBase.postMultipart("http://127.0.0.1:" + port, token, "p.jpg", "image/jpeg", content);
        assertThat(response.status()).isEqualTo(201);
        return response.json("$.id");
    }

    @Test
    void deletingAnAccountRemovesItsMediaFilesLinksPreferencesAndFeedbackOnly_BR16_11() {
        Session user = registerVerified("leaving.user", "leaving@example.com");
        Session stays = registerVerified("staying.user", "staying@example.com");
        for (Session session : new Session[] {user, stays}) {
            String token = session.accessToken();
            String avatar = uploadAs(token, ImageFixtures.jpeg(80, 60), port);
            uploadAs(token, ImageFixtures.jpeg(80, 60), port);
            assertThat(graphql("""
                    mutation($input: UpdateProfileInput!) { updateProfile(input: $input) { user { id } } }""",
                    Map.of("input", Map.of("avatarMediaId", avatar, "bio", "hello")), token).value("$.errors")).isNull();
            assertThat(graphql("""
                    mutation { setSocialLinks(input: { links: [{ platform: WEBSITE, url: "https://example.com" }] })
                      { user { id } } }""", token).value("$.errors")).isNull();
            assertThat(graphql("""
                    mutation { updateNotificationPreference(input: { type: CHECKIN_LIKED, pushEnabled: false })
                      { preferences { type } } }""", token).value("$.errors")).isNull();
            assertThat(graphql("""
                    mutation { sendFeedback(input: { text: "hello there", appVersion: "1.0.0" }) { success } }""",
                    token).value("$.errors")).isNull();
        }
        List<Map<String, Object>> files = jdbc.queryForList(
                "SELECT storage_key, thumb_key FROM media_object WHERE owner_id = ?", user.userId());
        assertThat(files).hasSize(2);
        for (Map<String, Object> keys : files) {
            assertThat(storage.get((String) keys.get("storage_key"))).isPresent();
            assertThat(storage.get((String) keys.get("thumb_key"))).isPresent();
        }
        List<Map<String, Object>> otherFiles = jdbc.queryForList(
                "SELECT storage_key, thumb_key FROM media_object WHERE owner_id = ?", stays.userId());

        GraphQlResponse response = deleteAccount(PASSWORD, user.accessToken());

        assertThat(response.value("$.errors")).isNull();
        for (String table : new String[] {"media_object", "social_link", "notification_preference", "feedback"}) {
            String column = table.equals("media_object") ? "owner_id" : "user_id";
            assertThat(count("SELECT count(*) FROM " + table + " WHERE " + column + " = ?", user.userId()))
                    .as(table).isZero();
            assertThat(count("SELECT count(*) FROM " + table + " WHERE " + column + " = ?", stays.userId()))
                    .as("other user's " + table).isPositive();
        }
        for (Map<String, Object> keys : files) {
            assertThat(storage.get((String) keys.get("storage_key"))).isEmpty();
            assertThat(storage.get((String) keys.get("thumb_key"))).isEmpty();
        }
        for (Map<String, Object> keys : otherFiles) {
            assertThat(storage.get((String) keys.get("storage_key"))).isPresent();
            assertThat(storage.get((String) keys.get("thumb_key"))).isPresent();
        }
        assertThat(count("SELECT count(*) FROM user_profile WHERE user_id = ?", user.userId())).isZero();
    }

    @Test
    void deletingAnAccountDeletesTheReportsItFiledAndTheReportsAboutIt_DATA_MODEL_9() {
        Session leaving = registerVerified("reporting.user", "reporting@example.com");
        Session stays = registerVerified("remaining.user", "remaining@example.com");
        Session third = registerVerified("third.user", "third@example.com");
        String insert = """
                INSERT INTO report (id, reporter_id, subject_user_id, target_type, target_id, reason, status, created_at)
                VALUES (gen_random_uuid(), ?, ?, 'USER', ?, 'SPAM', 'OPEN', now())""";
        jdbc.update(insert, leaving.userId(), stays.userId(), stays.userId());     // filed by the user
        jdbc.update(insert, stays.userId(), leaving.userId(), leaving.userId());   // about the user
        jdbc.update(insert, third.userId(), stays.userId(), stays.userId());       // unrelated

        GraphQlResponse response = deleteAccount(PASSWORD, leaving.accessToken());

        assertThat(response.value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM report")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM report WHERE reporter_id = ?", third.userId())).isEqualTo(1);
    }

    @Test
    void aFailedDeletionKeepsTheFiles_BR16_11() {
        Session user = registerVerified("careful.user", "careful@example.com");
        uploadAs(user.accessToken(), ImageFixtures.jpeg(80, 60), port);
        Map<String, Object> keys = jdbc.queryForMap("SELECT storage_key, thumb_key FROM media_object");

        GraphQlResponse response = deleteAccount("wrong-Password1", user.accessToken());

        assertThat(response.errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(count("SELECT count(*) FROM media_object")).isEqualTo(1);
        assertThat(storage.get((String) keys.get("storage_key"))).isPresent();
    }
}
