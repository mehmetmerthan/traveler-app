package com.gezgin.identity;

import com.gezgin.common.mail.MailMessage;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Helpers for the identity integration tests: calls through the real GraphQL endpoint and the in-memory mailbox. */
abstract class IdentityTestBase extends IntegrationTestBase {

    static final String PASSWORD = "Passw0rd!x";
    static final String NEW_PASSWORD = "Another1Pass";

    static final String AUTH_FIELDS = "accessToken accessTokenExpiresAt refreshToken refreshTokenExpiresAt"
            + " account { id email username role emailVerified firstName lastName language createdAt }";
    static final String CODE_FIELDS = "email resendCooldownSeconds codeTtlMinutes";

    private static final Pattern SIX_DIGITS = Pattern.compile("\\b\\d{6}\\b");

    /** A signed-in session as the client holds it. */
    record Session(String accessToken, String refreshToken, UUID userId) {}

    GraphQlResponse mutation(String operation, String inputType, String fields, Map<String, Object> input,
            String token) {
        return mutation(operation, inputType, fields, input, token, Map.of());
    }

    GraphQlResponse mutation(String operation, String inputType, String fields, Map<String, Object> input,
            String token, Map<String, String> headers) {
        String document = "mutation($input: " + inputType + "!) { " + operation + "(input: $input) { "
                + fields + " } }";
        return graphql(document, Map.of("input", input), token, headers);
    }

    static Map<String, Object> registerInput(String username, String email, String password) {
        Map<String, Object> input = new HashMap<>();
        input.put("firstName", "Ayse");
        input.put("lastName", "Yilmaz");
        input.put("username", username);
        input.put("email", email);
        input.put("password", password);
        input.put("passwordConfirmation", password);
        return input;
    }

    GraphQlResponse register(String username, String email, String password) {
        return mutation("register", "RegisterInput", CODE_FIELDS, registerInput(username, email, password), null);
    }

    GraphQlResponse verifyEmail(String email, String code) {
        return mutation("verifyEmail", "VerifyEmailInput", AUTH_FIELDS,
                Map.of("email", email, "code", code, "device", Map.of("label", "Pixel 8", "platform", "ANDROID")),
                null);
    }

    GraphQlResponse login(String login, String password) {
        return mutation("login", "LoginInput", AUTH_FIELDS,
                Map.of("login", login, "password", password, "device", Map.of("platform", "IOS")), null);
    }

    GraphQlResponse refresh(String refreshToken) {
        return mutation("refreshSession", "RefreshSessionInput", AUTH_FIELDS, Map.of("refreshToken", refreshToken),
                null);
    }

    GraphQlResponse logout(String refreshToken, String accessToken) {
        return mutation("logout", "LogoutInput", "success", Map.of("refreshToken", refreshToken), accessToken);
    }

    GraphQlResponse resend(String email) {
        return mutation("resendVerificationCode", "ResendVerificationCodeInput", CODE_FIELDS,
                Map.of("email", email), null);
    }

    GraphQlResponse requestReset(String email) {
        return mutation("requestPasswordReset", "RequestPasswordResetInput", CODE_FIELDS, Map.of("email", email), null);
    }

    GraphQlResponse resetPassword(String email, String code, String newPassword) {
        return mutation("resetPassword", "ResetPasswordInput", AUTH_FIELDS,
                Map.of("email", email, "code", code, "newPassword", newPassword), null);
    }

    GraphQlResponse changePassword(String current, String next, String accessToken) {
        return mutation("changePassword", "ChangePasswordInput", "success",
                Map.of("currentPassword", current, "newPassword", next), accessToken);
    }

    GraphQlResponse deleteAccount(String password, String accessToken) {
        return mutation("deleteAccount", "DeleteAccountInput", "success", Map.of("password", password), accessToken);
    }

    GraphQlResponse me(String accessToken) {
        return graphql("{ me { id email username role emailVerified firstName lastName language createdAt } }",
                accessToken);
    }

    /** All messages sent to the address, oldest first. */
    List<MailMessage> mailsTo(String email) {
        return mailbox.sent().stream().filter(m -> m.to().equals(email)).toList();
    }

    /** The six-digit code of the latest message to the address. */
    String latestCode(String email) {
        List<MailMessage> mails = mailsTo(email);
        if (mails.isEmpty()) {
            throw new AssertionError("No mail was sent to " + email);
        }
        Matcher matcher = SIX_DIGITS.matcher(mails.get(mails.size() - 1).text());
        if (!matcher.find()) {
            throw new AssertionError("No code in the latest mail to " + email);
        }
        return matcher.group();
    }

    static Session sessionOf(GraphQlResponse response, String operation) {
        return new Session(response.path("$.data." + operation + ".accessToken"),
                response.path("$.data." + operation + ".refreshToken"),
                UUID.fromString(response.path("$.data." + operation + ".account.id")));
    }

    /** Registers, verifies the email with the emailed code and returns the started session. */
    Session registerVerified(String username, String email) {
        GraphQlResponse registered = register(username, email, PASSWORD);
        if (registered.value("$.errors") != null) {
            throw new AssertionError("register failed: " + registered.body());
        }
        GraphQlResponse verified = verifyEmail(email, latestCode(email));
        if (verified.value("$.errors") != null) {
            throw new AssertionError("verifyEmail failed: " + verified.body());
        }
        return sessionOf(verified, "verifyEmail");
    }

    /** Registers and verifies, then signs in again so the account has a second, independent session. */
    Session signInAgain(String login) {
        GraphQlResponse response = login(login, PASSWORD);
        if (response.value("$.errors") != null) {
            throw new AssertionError("login failed: " + response.body());
        }
        return sessionOf(response, "login");
    }

    int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
