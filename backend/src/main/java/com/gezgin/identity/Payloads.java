package com.gezgin.identity;

import com.gezgin.common.i18n.Language;
import java.time.Instant;
import java.util.UUID;

/** GraphQL output types of the identity contract. */
public final class Payloads {

    private Payloads() {}

    /** The account as its owner sees it ({@code Account} in the schema). */
    public record AccountView(
            UUID id,
            String email,
            String username,
            Role role,
            boolean emailVerified,
            String firstName,
            String lastName,
            Language language,
            Instant createdAt) {}

    /** {@code AuthPayload}: a started session. The tokens are secrets; the record never prints them. */
    public record AuthPayload(
            String accessToken,
            Instant accessTokenExpiresAt,
            String refreshToken,
            Instant refreshTokenExpiresAt,
            AccountView account) {

        @Override
        public String toString() {
            return "AuthPayload[account=" + account.id() + "]";
        }
    }

    /** {@code CodeRequestPayload}: identical for every email, existing or not (BR-16.3). */
    public record CodeRequestPayload(String email, int resendCooldownSeconds, int codeTtlMinutes) {}

    /** {@code SuccessPayload}. */
    public record SuccessPayload(boolean success) {}
}
