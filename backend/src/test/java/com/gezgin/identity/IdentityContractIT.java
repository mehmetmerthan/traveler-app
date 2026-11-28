package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The identity contract (P2-01): every public operation is reachable without a token and, while
 * stubbed, answers NOT_IMPLEMENTED; every authenticated one answers UNAUTHENTICATED without a
 * token and NOT_IMPLEMENTED with one (API_CONTRACT sections 3 and 9).
 */
class IdentityContractIT extends IntegrationTestBase {

    private static final String AUTH_FIELDS = "accessToken accessTokenExpiresAt refreshToken refreshTokenExpiresAt"
            + " account { id email username role emailVerified firstName lastName language createdAt }";
    private static final String CODE_FIELDS = "email resendCooldownSeconds codeTtlMinutes";

    static Stream<Arguments> publicOperations() {
        return Stream.of(
                op("register", """
                        mutation { register(input: { firstName: "A", lastName: "B", username: "ab_c",
                          email: "a@b.co", password: "Passw0rdx", passwordConfirmation: "Passw0rdx" }) { %s } }
                        """.formatted(CODE_FIELDS)),
                op("verifyEmail", """
                        mutation { verifyEmail(input: { email: "a@b.co", code: "123456",
                          device: { label: "Pixel", platform: ANDROID } }) { %s } }
                        """.formatted(AUTH_FIELDS)),
                op("resendVerificationCode", """
                        mutation { resendVerificationCode(input: { email: "a@b.co" }) { %s } }
                        """.formatted(CODE_FIELDS)),
                op("login", """
                        mutation { login(input: { login: "ab_c", password: "Passw0rdx",
                          device: { platform: IOS } }) { %s } }
                        """.formatted(AUTH_FIELDS)),
                op("refreshSession", """
                        mutation { refreshSession(input: { refreshToken: "opaque" }) { %s } }
                        """.formatted(AUTH_FIELDS)),
                op("requestPasswordReset", """
                        mutation { requestPasswordReset(input: { email: "a@b.co" }) { %s } }
                        """.formatted(CODE_FIELDS)),
                op("resetPassword", """
                        mutation { resetPassword(input: { email: "a@b.co", code: "123456",
                          newPassword: "Passw0rdy" }) { %s } }
                        """.formatted(AUTH_FIELDS)));
    }

    static Stream<Arguments> authenticatedOperations() {
        return Stream.of(
                op("logout", "mutation { logout(input: { refreshToken: \"opaque\" }) { success } }"),
                op("changePassword", """
                        mutation { changePassword(input: { currentPassword: "Passw0rdx",
                          newPassword: "Passw0rdy" }) { success } }
                        """),
                op("deleteAccount", "mutation { deleteAccount(input: { password: \"Passw0rdx\" }) { success } }"),
                op("me", "{ me { id email username role emailVerified firstName lastName language createdAt } }"));
    }

    private static Arguments op(String name, String document) {
        return Arguments.of(name, document);
    }

    @ParameterizedTest(name = "{0} is public and not implemented")
    @MethodSource("publicOperations")
    void publicOperationIsReachableWithoutAToken(String name, String document) {
        GraphQlResponse response = graphql(document);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("NOT_IMPLEMENTED");
    }

    @ParameterizedTest(name = "{0} requires a token")
    @MethodSource("authenticatedOperations")
    void authenticatedOperationRejectsAnonymousCallers(String name, String document) {
        GraphQlResponse response = graphql(document);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @ParameterizedTest(name = "{0} is mapped for a signed-in caller")
    @MethodSource("authenticatedOperations")
    void authenticatedOperationReachesItsResolverWithAToken(String name, String document) {
        GraphQlResponse response = graphql(document, accessToken(UUID.randomUUID()));

        assertThat(response.errorCode()).isEqualTo("NOT_IMPLEMENTED");
    }
}
