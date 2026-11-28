package com.gezgin.common.security;

import java.util.Optional;

/**
 * The verifier used by the security chain (D-047): the signed token must be valid and its account
 * and session must still be usable, so revocation, suspension and deletion take effect on the
 * very next request. The role comes from the account, not from the token.
 */
final class SessionCheckingTokenVerifier implements AccessTokenVerifier {

    private final AccessTokenVerifier tokens;
    private final SessionStateChecker sessions;

    SessionCheckingTokenVerifier(AccessTokenVerifier tokens, SessionStateChecker sessions) {
        this.tokens = tokens;
        this.sessions = sessions;
    }

    @Override
    public Optional<AuthenticatedUser> verify(String token) {
        return tokens.verify(token)
                .filter(user -> user.sessionId() != null)
                .flatMap(user -> sessions.activeRole(user.userId(), user.sessionId())
                        .map(role -> new AuthenticatedUser(user.userId(), role, user.sessionId())));
    }
}
