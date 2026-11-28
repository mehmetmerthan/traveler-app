package com.gezgin.common.security;

import java.util.UUID;

/**
 * The principal of an authenticated request, derived from a verified access token.
 *
 * @param userId the account id (the token subject)
 * @param role the account role, for example {@code USER} or {@code ADMIN}
 * @param sessionId the session (refresh token family) the token belongs to, the {@code sid} claim;
 *     {@code null} for a token that carries none (such a token never passes the session check)
 */
public record AuthenticatedUser(UUID userId, String role, UUID sessionId) {

    public AuthenticatedUser(UUID userId, String role) {
        this(userId, role, null);
    }
}
