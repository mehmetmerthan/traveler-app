package com.gezgin.common.security;

import java.util.UUID;

/**
 * The principal of an authenticated request, derived from a verified access token.
 *
 * @param userId the account id (the token subject)
 * @param role the account role, for example {@code USER} or {@code ADMIN}
 */
public record AuthenticatedUser(UUID userId, String role) {}
