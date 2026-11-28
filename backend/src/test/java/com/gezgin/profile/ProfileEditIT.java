package com.gezgin.profile;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.media.MediaStorage;
import com.gezgin.support.GraphQlResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** updateProfile, setProfilePrivacy, setHometown, setSocialLinks, setLanguage (PRF-5, PRF-6, PRV-1, BR-8, BR-16.2). */
class ProfileEditIT extends ProfileTestBase {

    @Autowired
    MediaStorage storage;

    // ---- names, bio ------------------------------------------------------------------------

    @Test
    void namesAndBioAreChangedAndTrimmedAndTheOtherFieldsStay_PRF5() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = updateProfile(user.accessToken(),
                Map.of("firstName", "  Ayşe ", "lastName", "Yılmaz", "bio", "  Gezgin  "));

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.<String>path("$.data.updateProfile.user.firstName")).isEqualTo("Ayşe");
        assertThat(response.<String>path("$.data.updateProfile.user.lastName")).isEqualTo("Yılmaz");
        assertThat(response.<String>path("$.data.updateProfile.user.bio")).isEqualTo("Gezgin");
        assertThat(response.<String>path("$.data.updateProfile.account.firstName")).isEqualTo("Ayşe");
        assertThat(response.<String>path("$.data.updateProfile.account.id")).isEqualTo(user.id().toString());

        // A later edit that names one field leaves the others alone (omitted means unchanged).
        GraphQlResponse second = updateProfile(user.accessToken(), Map.of("bio", "Yeni"));
        assertThat(second.<String>path("$.data.updateProfile.user.firstName")).isEqualTo("Ayşe");
        assertThat(second.<String>path("$.data.updateProfile.user.bio")).isEqualTo("Yeni");
    }

    @Test
    void anEmptyBioClearsItAndAnOmittedBioKeepsIt_PRF5() {
        TestUser user = createSignedInUser();
        updateProfile(user.accessToken(), Map.of("bio", "Hello"));

        GraphQlResponse kept = updateProfile(user.accessToken(), Map.of("firstName", "Ada"));
        GraphQlResponse cleared = updateProfile(user.accessToken(), Map.of("bio", ""));
        GraphQlResponse spaces = updateProfile(user.accessToken(), Map.of("bio", "Again"));
        GraphQlResponse clearedBySpaces = updateProfile(user.accessToken(), Map.of("bio", "   "));

        assertThat(kept.<String>path("$.data.updateProfile.user.bio")).isEqualTo("Hello");
        assertThat(cleared.value("$.data.updateProfile.user.bio")).isNull();
        assertThat(spaces.<String>path("$.data.updateProfile.user.bio")).isEqualTo("Again");
        assertThat(clearedBySpaces.value("$.data.updateProfile.user.bio")).isNull();
    }

    @Test
    void theBioLimitIs160CharactersCountedAsCharactersNotBytes_D052() {
        TestUser user = createSignedInUser();

        GraphQlResponse exactly = updateProfile(user.accessToken(), Map.of("bio", "ğ".repeat(160)));
        GraphQlResponse over = updateProfile(user.accessToken(), Map.of("bio", "a".repeat(161)));

        assertThat(exactly.value("$.errors")).isNull();
        assertThat(over.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(over.<String>path("$.errors[0].extensions.fields[0].field")).isEqualTo("bio");
        assertThat(over.<String>path("$.errors[0].extensions.fields[0].rule")).isEqualTo("Size");
    }

    @Test
    void nameRulesAreEnforcedAndEveryViolationIsReported_D046() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = updateProfile(user.accessToken(),
                Map.of("firstName", "   ", "lastName", "x".repeat(51), "username", "A"));

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        List<Map<String, String>> fields = response.path("$.errors[0].extensions.fields");
        assertThat(fields).extracting(f -> f.get("field")).containsExactlyInAnyOrder("firstName", "lastName", "username");
        assertThat(userById(user.accessToken(), user.id()).<String>path("$.data.user.firstName")).isEqualTo("Test");
    }

    @Test
    void aNulCharacterIsRejectedInsteadOfBecomingAServerError_D046() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = updateProfile(user.accessToken(), Map.of("bio", "a\u0000b"));

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    // ---- username --------------------------------------------------------------------------

    @Test
    void theUsernameIsLowercasedAndChangeable_BR16_2() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = updateProfile(user.accessToken(), Map.of("username", "  Yeni.Ad_9 "));

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.<String>path("$.data.updateProfile.user.username")).isEqualTo("yeni.ad_9");
        assertThat(response.<String>path("$.data.updateProfile.account.username")).isEqualTo("yeni.ad_9");
        assertThat(userByUsername(user.accessToken(), "YENI.ad_9").value("$.errors")).isNull();
    }

    @Test
    void sendingTheCurrentUsernameIsNotAConflict_D052() {
        TestUser user = createSignedInUser();
        rename(user, "mine.name");

        GraphQlResponse same = updateProfile(user.accessToken(), Map.of("username", "mine.name"));
        GraphQlResponse differentCase = updateProfile(user.accessToken(), Map.of("username", "MINE.NAME"));

        assertThat(same.value("$.errors")).isNull();
        assertThat(differentCase.value("$.errors")).isNull();
    }

    @Test
    void aUsernameOfAnotherUserIsTakenCaseInsensitively_BR16_2() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        rename(other, "taken.name");

        for (String attempt : new String[] {"taken.name", "Taken.Name", "TAKEN.NAME"}) {
            GraphQlResponse response = updateProfile(user.accessToken(), Map.of("username", attempt));
            assertThat(response.errorCode()).as(attempt).isEqualTo("USERNAME_TAKEN");
        }
    }

    @Test
    void aTakenUsernameLeavesTheOtherFieldsOfTheSameRequestUnchanged_BR22() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        rename(other, "taken.name");

        GraphQlResponse response = updateProfile(user.accessToken(),
                Map.of("firstName", "Changed", "bio", "Changed bio", "username", "taken.name"));

        assertThat(response.errorCode()).isEqualTo("USERNAME_TAKEN");
        GraphQlResponse after = userById(user.accessToken(), user.id());
        assertThat(after.<String>path("$.data.user.firstName")).isEqualTo("Test");
        assertThat(after.value("$.data.user.bio")).isNull();
    }

    @Test
    void reservedAndMalformedUsernamesAreRejected_BR16_2() {
        TestUser user = createSignedInUser();

        for (String reserved : new String[] {"admin", "ad.min", "Support", "sys_tem"}) {
            GraphQlResponse response = updateProfile(user.accessToken(), Map.of("username", reserved));
            assertThat(response.errorCode()).as(reserved).isEqualTo("VALIDATION_FAILED");
            assertThat(response.<String>path("$.errors[0].extensions.fields[0].rule")).isEqualTo("Reserved");
        }
        for (String malformed : new String[] {"ab", "a".repeat(21), "has space", "çay.içer", "dash-name", ""}) {
            GraphQlResponse response = updateProfile(user.accessToken(), Map.of("username", malformed));
            assertThat(response.errorCode()).as(malformed).isEqualTo("VALIDATION_FAILED");
        }
    }

    @Test
    void twoConcurrentChangesToTheSameUsernameLetExactlyOneWin_BR16_2() throws Exception {
        TestUser first = createSignedInUser();
        TestUser second = createSignedInUser();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<GraphQlResponse>> results = new ArrayList<>();
            for (TestUser user : List.of(first, second)) {
                Callable<GraphQlResponse> call = () -> {
                    start.await();
                    return updateProfile(user.accessToken(), Map.of("username", "race.winner"));
                };
                results.add(pool.submit(call));
            }
            start.countDown();

            List<String> codes = new ArrayList<>();
            for (Future<GraphQlResponse> result : results) {
                GraphQlResponse response = result.get();
                codes.add(response.value("$.errors") == null ? "OK" : response.errorCode());
            }

            assertThat(codes).containsExactlyInAnyOrder("OK", "USERNAME_TAKEN");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM user_account WHERE username = 'race.winner'",
                    Integer.class)).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void theDatabaseConstraintIsTheFinalGuardWhenTheCheckIsRacedPast_BR16_2() {
        TestUser first = createSignedInUser();
        TestUser second = createSignedInUser();
        rename(first, "guarded.name");

        // A direct write bypasses the application check: the unique index on lower(username) still refuses it.
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                jdbc.update("UPDATE user_account SET username = 'GUARDED.name' WHERE id = ?", second.id()))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    }

    // ---- avatar and cover ------------------------------------------------------------------

    @Test
    void anUploadedImageBecomesTheAvatarAndIsMarkedAttached_BR17_3() {
        TestUser user = createSignedInUser();
        UUID media = uploadedMedia(user);

        GraphQlResponse response = updateProfile(user.accessToken(), Map.of("avatarMediaId", media.toString()));

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.<String>path("$.data.updateProfile.user.avatar.id")).isEqualTo(media.toString());
        String url = response.path("$.data.updateProfile.user.avatar.url");
        assertThat(url).startsWith(baseUrl() + "/api/media/files/");
        assertThat(response.<String>path("$.data.updateProfile.user.avatar.thumbnailUrl"))
                .startsWith(baseUrl() + "/api/media/files/").isNotEqualTo(url);
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT attached_to_type, attached_to_id FROM media_object WHERE id = ?", media);
        assertThat(row.get("attached_to_type")).isEqualTo("AVATAR");
        assertThat(row.get("attached_to_id")).isEqualTo(user.id());
        assertThat(download(user.accessToken(), url).status()).isEqualTo(200);
    }

    @Test
    void replacingTheAvatarRemovesTheOldImageAtOnce_BR17_3() {
        TestUser user = createSignedInUser();
        UUID first = uploadedMedia(user);
        GraphQlResponse withFirst = updateProfile(user.accessToken(), Map.of("avatarMediaId", first.toString()));
        String oldUrl = withFirst.path("$.data.updateProfile.user.avatar.url");
        String oldKey = oldUrl.substring(oldUrl.lastIndexOf('/') + 1);
        assertThat(storage.get(oldKey)).isPresent();
        UUID second = uploadedMedia(user);

        GraphQlResponse response = updateProfile(user.accessToken(), Map.of("avatarMediaId", second.toString()));

        assertThat(response.<String>path("$.data.updateProfile.user.avatar.id")).isEqualTo(second.toString());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_object WHERE id = ?", Integer.class, first)).isZero();
        assertThat(storage.get(oldKey)).isEmpty();
        assertThat(download(user.accessToken(), oldUrl).status()).isEqualTo(404);
    }

    @Test
    void sendingTheCurrentAvatarAgainIsANoOpSoARetryIsSafe_D052() {
        TestUser user = createSignedInUser();
        UUID media = uploadedMedia(user);
        updateProfile(user.accessToken(), Map.of("avatarMediaId", media.toString()));

        GraphQlResponse retry = updateProfile(user.accessToken(), Map.of("avatarMediaId", media.toString()));

        assertThat(retry.value("$.errors")).isNull();
        assertThat(retry.<String>path("$.data.updateProfile.user.avatar.id")).isEqualTo(media.toString());
    }

    @Test
    void clearingTheAvatarAndTheCoverRemovesTheImages_PRF5() {
        TestUser user = createSignedInUser();
        UUID avatar = uploadedMedia(user);
        UUID cover = uploadedMedia(user);
        updateProfile(user.accessToken(), Map.of("avatarMediaId", avatar.toString(), "coverMediaId", cover.toString()));
        assertThat(userById(user.accessToken(), user.id()).<String>path("$.data.user.cover.id"))
                .isEqualTo(cover.toString());

        GraphQlResponse response = updateProfile(user.accessToken(), Map.of("clearAvatar", true, "clearCover", true));

        assertThat(response.value("$.data.updateProfile.user.avatar")).isNull();
        assertThat(response.value("$.data.updateProfile.user.cover")).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_object WHERE owner_id = ?", Integer.class, user.id()))
                .isZero();
    }

    @Test
    void anotherUsersMediaIsMediaInvalidAndNothingIsAttached_BR17_3() {
        TestUser owner = createSignedInUser();
        TestUser thief = createSignedInUser();
        UUID media = uploadedMedia(owner);

        GraphQlResponse response = updateProfile(thief.accessToken(),
                Map.of("firstName", "Stolen", "avatarMediaId", media.toString()));

        assertThat(response.errorCode()).isEqualTo("MEDIA_INVALID");
        assertThat(jdbc.queryForObject("SELECT attached_to_type FROM media_object WHERE id = ?", String.class, media))
                .isNull();
        assertThat(userById(thief.accessToken(), thief.id()).<String>path("$.data.user.firstName")).isEqualTo("Test");
        assertThat(userById(thief.accessToken(), thief.id()).value("$.data.user.avatar")).isNull();
    }

    @Test
    void unknownMalformedAndAlreadyAttachedMediaAreMediaInvalid_BR17_3() {
        TestUser user = createSignedInUser();
        UUID attached = uploadedMedia(user);
        updateProfile(user.accessToken(), Map.of("coverMediaId", attached.toString()));

        for (String id : new String[] {UUID.randomUUID().toString(), "not-a-uuid", attached.toString()}) {
            GraphQlResponse response = updateProfile(user.accessToken(), Map.of("avatarMediaId", id));
            assertThat(response.errorCode()).as(id).isEqualTo("MEDIA_INVALID");
        }
        assertThat(userById(user.accessToken(), user.id()).value("$.data.user.avatar")).isNull();
    }

    @Test
    void aMediaIdTogetherWithItsClearFlagIsValidationFailed_D052() {
        TestUser user = createSignedInUser();
        UUID media = uploadedMedia(user);

        GraphQlResponse avatar = updateProfile(user.accessToken(),
                Map.of("avatarMediaId", media.toString(), "clearAvatar", true));
        GraphQlResponse cover = updateProfile(user.accessToken(),
                Map.of("coverMediaId", media.toString(), "clearCover", true));

        assertThat(avatar.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(avatar.<String>path("$.errors[0].extensions.fields[0].field")).isEqualTo("avatarMediaId");
        assertThat(cover.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(jdbc.queryForObject("SELECT attached_to_type FROM media_object WHERE id = ?", String.class, media))
                .isNull();
    }

    @Test
    void parallelAttachesOfOneImageGiveExactlyOneSuccess_BR17_3() throws Exception {
        TestUser user = createSignedInUser();
        UUID media = uploadedMedia(user);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<GraphQlResponse>> results = new ArrayList<>();
            for (String field : List.of("avatarMediaId", "coverMediaId")) {
                results.add(pool.submit(() -> {
                    start.await();
                    return updateProfile(user.accessToken(), Map.of(field, media.toString()));
                }));
            }
            start.countDown();

            List<String> codes = new ArrayList<>();
            for (Future<GraphQlResponse> result : results) {
                GraphQlResponse response = result.get();
                codes.add(response.value("$.errors") == null ? "OK" : response.errorCode());
            }

            assertThat(codes).containsExactlyInAnyOrder("OK", "MEDIA_INVALID");
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM user_profile WHERE user_id = ? AND (avatar_media_id = ? OR cover_media_id = ?)",
                    Integer.class, user.id(), media, media)).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoUsersAttachingTheSameImageConcurrentlyGiveOneSuccessAndOneMediaInvalid_BR17_3() throws Exception {
        TestUser owner = createSignedInUser();
        TestUser other = createSignedInUser();
        UUID media = uploadedMedia(owner);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<GraphQlResponse>> results = new ArrayList<>();
            for (TestUser user : List.of(owner, other)) {
                results.add(pool.submit(() -> {
                    start.await();
                    return updateProfile(user.accessToken(), Map.of("avatarMediaId", media.toString()));
                }));
            }
            start.countDown();

            List<String> codes = new ArrayList<>();
            for (Future<GraphQlResponse> result : results) {
                GraphQlResponse response = result.get();
                codes.add(response.value("$.errors") == null ? "OK" : response.errorCode());
            }

            // The other user never owned it, so only the owner can win.
            assertThat(codes).containsExactlyInAnyOrder("OK", "MEDIA_INVALID");
            assertThat(userById(owner.accessToken(), owner.id()).<String>path("$.data.user.avatar.id"))
                    .isEqualTo(media.toString());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void oneImageCannotBeUsedAsAvatarAndCoverAtOnce_BR17_3() {
        TestUser user = createSignedInUser();
        UUID media = uploadedMedia(user);

        GraphQlResponse response = updateProfile(user.accessToken(),
                Map.of("avatarMediaId", media.toString(), "coverMediaId", media.toString()));

        assertThat(response.errorCode()).isEqualTo("MEDIA_INVALID");
        assertThat(userById(user.accessToken(), user.id()).value("$.data.user.avatar")).isNull();
    }

    // ---- privacy ---------------------------------------------------------------------------

    @Test
    void thePrivacyFlagIsStoredAndIdempotent_PRV1() {
        TestUser user = createSignedInUser();

        GraphQlResponse on = setPrivacy(user.accessToken(), true);
        GraphQlResponse onAgain = setPrivacy(user.accessToken(), true);
        GraphQlResponse off = setPrivacy(user.accessToken(), false);

        assertThat(on.<Boolean>path("$.data.setProfilePrivacy.user.isPrivate")).isTrue();
        assertThat(onAgain.<Boolean>path("$.data.setProfilePrivacy.user.isPrivate")).isTrue();
        assertThat(off.<Boolean>path("$.data.setProfilePrivacy.user.isPrivate")).isFalse();
        assertThat(off.<Boolean>path("$.data.setProfilePrivacy.user.isContentHidden")).isFalse();
        assertThat(jdbc.queryForObject("SELECT is_private FROM user_profile WHERE user_id = ?", Boolean.class,
                user.id())).isFalse();
    }

    // ---- hometown --------------------------------------------------------------------------

    @Test
    void theHometownIsSetReplacedAndCleared_BR8() {
        TestUser user = createSignedInUser();

        GraphQlResponse set = setHometown(user.accessToken(), "06");
        GraphQlResponse replaced = setHometown(user.accessToken(), "34");
        GraphQlResponse cleared = setHometown(user.accessToken(), null);

        assertThat(set.<String>path("$.data.setHometown.user.hometown.code")).isEqualTo("06");
        assertThat(set.<String>path("$.data.setHometown.user.hometown.name")).isEqualTo("Ankara");
        assertThat(set.<String>path("$.data.setHometown.user.hometown.artworkKey")).isEqualTo("hometown-06");
        assertThat(replaced.<String>path("$.data.setHometown.user.hometown.code")).isEqualTo("34");
        assertThat(replaced.<String>path("$.data.setHometown.user.hometown.name")).isEqualTo("İstanbul");
        assertThat(cleared.value("$.errors")).isNull();
        assertThat(cleared.value("$.data.setHometown.user.hometown")).isNull();
        assertThat(jdbc.queryForObject("SELECT hometown_province_code FROM user_profile WHERE user_id = ?",
                String.class, user.id())).isNull();
        // BR-8.2: it is an attribute, not a reward.
        assertThat(jdbc.queryForObject("SELECT total_points FROM user_stats WHERE user_id = ?", Long.class,
                user.id())).isZero();
    }

    @Test
    void anOmittedProvinceCodeAlsoClearsTheHometown_BR8_1() {
        TestUser user = createSignedInUser();
        setHometown(user.accessToken(), "06");

        GraphQlResponse response = mutate(user.accessToken(), "setHometown", "SetHometownInput", new HashMap<>());

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.value("$.data.setHometown.user.hometown")).isNull();
    }

    @Test
    void anUnknownProvinceCodeIsValidationFailedAndKeepsTheOldHometown_BR8() {
        TestUser user = createSignedInUser();
        setHometown(user.accessToken(), "06");

        for (String code : new String[] {"00", "82", "99", "6", "006", "ab", " ", "'; DROP TABLE province;--"}) {
            GraphQlResponse response = setHometown(user.accessToken(), code);
            assertThat(response.errorCode()).as(code).isEqualTo("VALIDATION_FAILED");
        }
        assertThat(userById(user.accessToken(), user.id()).<String>path("$.data.user.hometown.code")).isEqualTo("06");
    }

    // ---- social links ----------------------------------------------------------------------

    @Test
    void socialLinksReplaceTheWholeSetAndCanBeEmptied_PRF6() {
        TestUser user = createSignedInUser();

        GraphQlResponse first = setLinks(user.accessToken(), List.of(
                link("WEBSITE", "https://example.com/me"), link("INSTAGRAM", "https://instagram.com/ada")));
        GraphQlResponse second = setLinks(user.accessToken(), List.of(link("X", "https://x.com/ada")));
        GraphQlResponse empty = setLinks(user.accessToken(), List.of());

        // Links come back in the order of the platform list of the contract.
        assertThat(first.<List<Map<String, String>>>path("$.data.setSocialLinks.user.socialLinks")).containsExactly(
                Map.of("platform", "INSTAGRAM", "url", "https://instagram.com/ada"),
                Map.of("platform", "WEBSITE", "url", "https://example.com/me"));
        assertThat(second.<List<Map<String, String>>>path("$.data.setSocialLinks.user.socialLinks"))
                .containsExactly(Map.of("platform", "X", "url", "https://x.com/ada"));
        assertThat(empty.<List<?>>path("$.data.setSocialLinks.user.socialLinks")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM social_link WHERE user_id = ?", Integer.class, user.id()))
                .isZero();
    }

    @Test
    void invalidSocialLinkSetsAreRejectedWholeAndKeepTheOldSet_D052() {
        TestUser user = createSignedInUser();
        setLinks(user.accessToken(), List.of(link("WEBSITE", "https://example.com")));

        List<List<Map<String, Object>>> bad = List.of(
                List.of(link("WEBSITE", "http://example.com")),
                List.of(link("WEBSITE", "ftp://example.com")),
                List.of(link("WEBSITE", "javascript:alert(1)")),
                List.of(link("WEBSITE", "//example.com")),
                List.of(link("WEBSITE", "https://user:pass@example.com")),
                List.of(link("WEBSITE", "https://user@example.com")),
                List.of(link("WEBSITE", "https://")),
                List.of(link("WEBSITE", "https:///path")),
                List.of(link("WEBSITE", "https://exa mple.com")),
                List.of(link("WEBSITE", "https://example.com/a b")),
                List.of(link("WEBSITE", "https://example.com/\tx")),
                List.of(link("WEBSITE", "")),
                List.of(link("WEBSITE", "https://example.com/" + "a".repeat(200))),
                List.of(link("WEBSITE", "https://example.com"), link("WEBSITE", "https://example.org")),
                List.of(link("X", "https://x.com/a"), link("X", "https://x.com/b"), link("TIKTOK", "https://tiktok.com/@a"),
                        link("FACEBOOK", "https://facebook.com/a"), link("YOUTUBE", "https://youtube.com/a"),
                        link("LINKEDIN", "https://linkedin.com/in/a"), link("WEBSITE", "https://a.com"),
                        link("INSTAGRAM", "https://instagram.com/a")));
        for (List<Map<String, Object>> links : bad) {
            GraphQlResponse response = setLinks(user.accessToken(), links);
            assertThat(response.errorCode()).as(links.toString()).isEqualTo("VALIDATION_FAILED");
        }
        assertThat(userById(user.accessToken(), user.id()).<List<?>>path("$.data.user.socialLinks")).hasSize(1);
    }

    @Test
    void aUrlOfExactly200CharactersAndAnUppercaseSchemeAreAccepted_D052() {
        TestUser user = createSignedInUser();
        String exactly = "https://example.com/" + "a".repeat(200 - "https://example.com/".length());

        GraphQlResponse response = setLinks(user.accessToken(), List.of(link("WEBSITE", exactly)));
        GraphQlResponse upper = setLinks(user.accessToken(), List.of(link("WEBSITE", "HTTPS://Example.com/Path")));

        assertThat(exactly).hasSize(200);
        assertThat(response.value("$.errors")).isNull();
        assertThat(upper.value("$.errors")).isNull();
    }

    // ---- language --------------------------------------------------------------------------

    @Test
    void theLanguageIsStoredOnTheProfileAndShownOnTheAccount_SET1() {
        TestUser user = createSignedInUser();

        GraphQlResponse en = mutate(user.accessToken(), "setLanguage", "SetLanguageInput", Map.of("language", "EN"));
        GraphQlResponse enAgain = mutate(user.accessToken(), "setLanguage", "SetLanguageInput", Map.of("language", "EN"));
        GraphQlResponse me = graphql("{ me { language } }", user.accessToken());

        assertThat(en.<String>path("$.data.setLanguage.account.language")).isEqualTo("EN");
        assertThat(enAgain.value("$.errors")).isNull();
        assertThat(me.<String>path("$.data.me.language")).isEqualTo("EN");
        assertThat(jdbc.queryForObject("SELECT language FROM user_profile WHERE user_id = ?", String.class, user.id()))
                .isEqualTo("EN");
        GraphQlResponse tr = mutate(user.accessToken(), "setLanguage", "SetLanguageInput", Map.of("language", "TR"));
        assertThat(tr.<String>path("$.data.setLanguage.account.language")).isEqualTo("TR");
    }

    @Test
    void anUnsupportedLanguageIsRejectedBySchema_SET1() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = mutate(user.accessToken(), "setLanguage", "SetLanguageInput", Map.of("language", "DE"));

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
    }
}
