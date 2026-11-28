package com.gezgin.common.security;

import java.util.Optional;

/**
 * Verifies a bearer access token (D-024). An empty result means "not authenticated": a missing,
 * malformed, tampered or expired token never fails the request, it just leaves it anonymous.
 * Whether the account is still active is checked by the identity module once it exists (P2-02).
 */
public interface AccessTokenVerifier {

    Optional<AuthenticatedUser> verify(String token);
}
