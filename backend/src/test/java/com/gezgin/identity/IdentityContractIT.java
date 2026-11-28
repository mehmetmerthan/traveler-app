package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The identity contract (API_CONTRACT sections 3 and 10): the public operations are reachable
 * without a token and answer with their own domain errors, every authenticated one answers
 * UNAUTHENTICATED without a token and works with one.
 */
class IdentityContractIT extends IdentityTestBase {

    /** Each public operation called anonymously with well-formed input that no account matches. */
    static Stream<Arguments> publicOperations() {
        return Stream.of(
                Arguments.of("register", """
                        mutation { register(input: { firstName: "A", lastName: "B", username: "abc",
                          email: "a@b.co", password: "weak", passwordConfirmation: "weak" }) { %s } }
                        """.formatted(CODE_FIELDS), "VALIDATION_FAILED"),
                Arguments.of("verifyEmail", """
                        mutation { verifyEmail(input: { email: "a@b.co", code: "123456" }) { %s } }
                        """.formatted(AUTH_FIELDS), "INVALID_CODE"),
                Arguments.of("resendVerificationCode", """
                        mutation { resendVerificationCode(input: { email: "a@b.co" }) { %s } }
                        """.formatted(CODE_FIELDS), null),
                Arguments.of("login", """
                        mutation { login(input: { login: "ab_c", password: "Passw0rdx" }) { %s } }
                        """.formatted(AUTH_FIELDS), "INVALID_CREDENTIALS"),
                Arguments.of("refreshSession", """
                        mutation { refreshSession(input: { refreshToken: "opaque" }) { %s } }
                        """.formatted(AUTH_FIELDS), "UNAUTHENTICATED"),
                Arguments.of("requestPasswordReset", """
                        mutation { requestPasswordReset(input: { email: "a@b.co" }) { %s } }
                        """.formatted(CODE_FIELDS), null),
                Arguments.of("resetPassword", """
                        mutation { resetPassword(input: { email: "a@b.co", code: "123456",
                          newPassword: "Passw0rdy" }) { %s } }
                        """.formatted(AUTH_FIELDS), "INVALID_CODE"));
    }

    static Stream<Arguments> authenticatedOperations() {
        return Stream.of(
                Arguments.of("logout", "mutation { logout(input: { refreshToken: \"opaque\" }) { success } }"),
                Arguments.of("changePassword", """
                        mutation { changePassword(input: { currentPassword: "Passw0rdx",
                          newPassword: "Passw0rdy" }) { success } }
                        """),
                Arguments.of("deleteAccount",
                        "mutation { deleteAccount(input: { password: \"Passw0rdx\" }) { success } }"),
                Arguments.of("me", "{ me { id email username role emailVerified firstName lastName language createdAt } }"));
    }

    @ParameterizedTest(name = "{0} is reachable without a token")
    @MethodSource("publicOperations")
    void publicOperationIsReachableAnonymously(String name, String document, String expectedErrorCode) {
        GraphQlResponse response = graphql(document);

        assertThat(response.status()).isEqualTo(200);
        if (expectedErrorCode == null) {
            assertThat(response.value("$.errors")).isNull();
            assertThat(response.<String>path("$.data." + name + ".email")).isEqualTo("a@b.co");
        } else {
            assertThat(response.errorCode()).isEqualTo(expectedErrorCode);
        }
    }

    @ParameterizedTest(name = "{0} requires a token")
    @MethodSource("authenticatedOperations")
    void authenticatedOperationRejectsAnonymousCallers(String name, String document) {
        GraphQlResponse response = graphql(document);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @ParameterizedTest(name = "{0} rejects a token whose session does not exist")
    @MethodSource("authenticatedOperations")
    void authenticatedOperationRejectsATokenWithoutASession(String name, String document) {
        GraphQlResponse response = graphql(document, accessToken(java.util.UUID.randomUUID()));

        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @ParameterizedTest(name = "{0} is mapped for a signed-in caller")
    @MethodSource("authenticatedOperations")
    void authenticatedOperationReachesItsResolverWithASession(String name, String document) {
        GraphQlResponse response = graphql(document, createSignedInUser().accessToken());

        // The resolver ran: it answers with its own result or a domain error, never UNAUTHENTICATED.
        if (response.value("$.errors") != null) {
            assertThat(response.errorCode()).isEqualTo("INVALID_CREDENTIALS");
        } else {
            assertThat(response.<Object>value("$.data." + name)).isNotNull();
        }
    }
}
