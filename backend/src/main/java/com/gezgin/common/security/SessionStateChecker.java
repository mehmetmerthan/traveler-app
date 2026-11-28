package com.gezgin.common.security;

import java.util.Optional;
import java.util.UUID;

/**
 * Port to the identity module for the per-request check of D-047: a verified token is accepted
 * only while its account exists, is verified and not suspended, and its session is not revoked.
 */
public interface SessionStateChecker {

    /**
     * @return the account's current role when the account and the session are usable, otherwise empty
     */
    Optional<String> activeRole(UUID userId, UUID sessionId);
}
