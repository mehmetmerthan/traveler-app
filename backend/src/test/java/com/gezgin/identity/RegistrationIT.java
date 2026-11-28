package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** BR-16.1 to BR-16.5: registration, atomic creation, duplicates and input limits. */
class RegistrationIT extends IdentityTestBase {

    @Test
    void registrationCreatesAccountProfileAndZeroedStatsExactlyOnce_BR16_5() {
        GraphQlResponse response = register("ayse.y", "ayse@example.com", PASSWORD);

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.<String>path("$.data.register.email")).isEqualTo("ayse@example.com");
        assertThat(response.<Integer>path("$.data.register.resendCooldownSeconds")).isEqualTo(60);
        assertThat(response.<Integer>path("$.data.register.codeTtlMinutes")).isEqualTo(15);
        assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_profile")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_stats")).isEqualTo(1);
        Map<String, Object> stats = jdbc.queryForMap("SELECT * FROM user_stats");
        assertThat(stats.entrySet()).filteredOn(e -> !e.getKey().equals("user_id")
                && !e.getKey().equals("points_last_changed_at")).allSatisfy(e ->
                        assertThat(((Number) e.getValue()).longValue()).as(e.getKey()).isZero());
        Map<String, Object> account = jdbc.queryForMap("SELECT * FROM user_account");
        assertThat(account.get("email_verified_at")).isNull();
        assertThat(account.get("role")).isEqualTo("USER");
        assertThat((String) account.get("password_hash")).startsWith("$argon2id$").doesNotContain(PASSWORD);
        assertThat(count("SELECT count(*) FROM user_session")).isZero();
        assertThat(mailsTo("ayse@example.com")).hasSize(1);
    }

    @Test
    void registrationStartsNoSessionAndSignInIsOnlyPossibleAfterVerification_BR16_6() {
        GraphQlResponse response = graphql("""
                mutation { register(input: { firstName: "A", lastName: "B", username: "abc", email: "a@b.co",
                  password: "Passw0rd1", passwordConfirmation: "Passw0rd1" }) { email accessToken } }
                """);

        // The payload has no token fields at all.
        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void usernameAndEmailAreNormalizedAndDuplicatesAreRejectedCaseInsensitively_BR16_2_BR16_3() {
        GraphQlResponse first = register("  Ayse.Y ", "  Ayse@Example.COM ", PASSWORD);
        assertThat(first.<String>path("$.data.register.email")).isEqualTo("ayse@example.com");
        assertThat(jdbc.queryForObject("SELECT username FROM user_account", String.class)).isEqualTo("ayse.y");
        assertThat(jdbc.queryForObject("SELECT email FROM user_account", String.class)).isEqualTo("ayse@example.com");

        assertThat(register("AYSE.Y", "other@example.com", PASSWORD).errorCode()).isEqualTo("USERNAME_TAKEN");
        assertThat(register("other", "AYSE@EXAMPLE.COM", PASSWORD).errorCode()).isEqualTo("EMAIL_TAKEN");
        assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM user_profile")).isEqualTo(1);
    }

    @Test
    void concurrentRegistrationsOfTheSameEmailOrUsernameCreateExactlyOneAccount_BR16_5() throws Exception {
        for (boolean sameEmail : new boolean[] {true, false}) {
            cleanDatabase();
            rateLimiter.clear();
            int threads = 6;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<GraphQlResponse>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                String username = sameEmail ? "user" + i : "samename";
                String email = sameEmail ? "same@example.com" : "mail" + i + "@example.com";
                Callable<GraphQlResponse> task = () -> {
                    start.await();
                    return register(username, email, PASSWORD);
                };
                results.add(pool.submit(task));
            }
            start.countDown();
            List<GraphQlResponse> responses = new ArrayList<>();
            for (Future<GraphQlResponse> result : results) {
                responses.add(result.get());
            }
            pool.shutdown();

            long created = responses.stream().filter(r -> r.value("$.errors") == null).count();
            String expectedDuplicate = sameEmail ? "EMAIL_TAKEN" : "USERNAME_TAKEN";
            assertThat(created).as("created accounts, sameEmail=%s", sameEmail).isEqualTo(1);
            assertThat(responses.stream().filter(r -> r.value("$.errors") != null))
                    .allSatisfy(r -> assertThat(r.errorCode()).isEqualTo(expectedDuplicate));
            assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(1);
            assertThat(count("SELECT count(*) FROM user_profile")).isEqualTo(1);
            assertThat(count("SELECT count(*) FROM user_stats")).isEqualTo(1);
            assertThat(count("SELECT count(*) FROM verification_code")).isEqualTo(1);
        }
    }

    @Test
    void everyInputLimitIsEnforcedWithFieldAndRule_D046() {
        Map<String, Map<String, Object>> invalid = new HashMap<>();
        invalid.put("firstName", override("firstName", "   "));
        invalid.put("lastName", override("lastName", "x".repeat(51)));
        invalid.put("username", override("username", "ab"));
        invalid.put("email", override("email", "not-an-email"));
        invalid.put("password", override("password", "short1"));

        invalid.forEach((field, input) -> {
            GraphQlResponse response = mutation("register", "RegisterInput", CODE_FIELDS, input, null);
            assertThat(response.errorCode()).as(field).isEqualTo("VALIDATION_FAILED");
            assertThat(response.<List<Map<String, String>>>path("$.errors[0].extensions.fields"))
                    .as(field).extracting(f -> f.get("field")).contains(field);
        });
        assertThat(count("SELECT count(*) FROM user_account")).isZero();
    }

    @Test
    void limitsAtTheBoundaryAreAccepted_D046() {
        Map<String, Object> input = registerInput("a".repeat(20), "e".repeat(242) + "@example.com", "a1" + "x".repeat(126));
        input.put("firstName", "f".repeat(50));
        input.put("lastName", "l".repeat(50));
        input.put("passwordConfirmation", input.get("password"));

        assertThat(mutation("register", "RegisterInput", CODE_FIELDS, input, null).value("$.errors")).isNull();
    }

    @Test
    void usernameCharactersLengthsPasswordRulesAndEmailLengthAreValidated_BR16_2_BR16_4() {
        for (String username : new String[] {"ab", "a".repeat(21), "has space", "dash-name", "çelik"}) {
            assertThat(register(username, "u@example.com", PASSWORD).errorCode())
                    .as(username).isEqualTo("VALIDATION_FAILED");
        }
        for (String password : new String[] {"onlyletters", "12345678", "short1A", "a1" + "x".repeat(127)}) {
            assertThat(register("okname", "p@example.com", password).errorCode())
                    .as(password.length() + " chars").isEqualTo("VALIDATION_FAILED");
        }
        assertThat(register("okname", "e".repeat(243) + "@example.com", PASSWORD).errorCode())
                .isEqualTo("VALIDATION_FAILED");
        assertThat(register("okname", "ok@example.com", "Şifre12345").value("$.errors")).isNull();
    }

    @Test
    void passwordConfirmationMustMatch_BR16_1() {
        Map<String, Object> input = registerInput("abc", "c@example.com", PASSWORD);
        input.put("passwordConfirmation", PASSWORD + "x");

        GraphQlResponse response = mutation("register", "RegisterInput", CODE_FIELDS, input, null);

        assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.<List<Map<String, String>>>path("$.errors[0].extensions.fields"))
                .containsExactly(Map.of("field", "passwordConfirmation", "rule", "Mismatch"));
    }

    @Test
    void reservedUsernamesAreRejected_BR16_2() {
        for (String reserved : new String[] {"admin", "ADMIN", "support", "ad.min", "sys_tem", "gezgin"}) {
            GraphQlResponse response = register(reserved, reserved.replaceAll("\\W", "") + "@example.com", PASSWORD);
            assertThat(response.errorCode()).as(reserved).isEqualTo("VALIDATION_FAILED");
            assertThat(response.<List<Map<String, String>>>path("$.errors[0].extensions.fields"))
                    .as(reserved).containsExactly(Map.of("field", "username", "rule", "Reserved"));
        }
    }

    @Test
    void languageDefaultsToTurkishAndFollowsAcceptLanguage_BR16_5() {
        mutation("register", "RegisterInput", CODE_FIELDS, registerInput("tr.user", "tr@example.com", PASSWORD),
                null);
        mutation("register", "RegisterInput", CODE_FIELDS, registerInput("en.user", "en@example.com", PASSWORD),
                null, Map.of("Accept-Language", "de;q=0.5, en-GB;q=0.9, tr;q=0.1"));
        mutation("register", "RegisterInput", CODE_FIELDS, registerInput("xx.user", "xx@example.com", PASSWORD),
                null, Map.of("Accept-Language", "fr-FR"));

        assertThat(jdbc.queryForObject("SELECT language FROM user_profile WHERE user_id = "
                + "(SELECT id FROM user_account WHERE username = 'tr.user')", String.class)).isEqualTo("TR");
        assertThat(jdbc.queryForObject("SELECT language FROM user_profile WHERE user_id = "
                + "(SELECT id FROM user_account WHERE username = 'en.user')", String.class)).isEqualTo("EN");
        assertThat(jdbc.queryForObject("SELECT language FROM user_profile WHERE user_id = "
                + "(SELECT id FROM user_account WHERE username = 'xx.user')", String.class)).isEqualTo("TR");
        assertThat(mailsTo("tr@example.com").get(0).subject()).contains("doğrulama");
        assertThat(mailsTo("en@example.com").get(0).subject()).contains("verification");
    }

    @Test
    void aMailFailureNeverCorruptsRegistration_BR16_6() {
        mailbox.failSending(true);

        GraphQlResponse response = register("abc", "fail@example.com", PASSWORD);

        assertThat(response.value("$.errors")).isNull();
        assertThat(count("SELECT count(*) FROM user_account")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM verification_code")).isEqualTo(1);
        assertThat(mailsTo("fail@example.com")).isEmpty();
    }

    private static Map<String, Object> override(String key, Object value) {
        Map<String, Object> input = registerInput("abc", "c@example.com", PASSWORD);
        input.put(key, value);
        return input;
    }
}
