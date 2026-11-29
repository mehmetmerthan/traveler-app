package com.gezgin.identity;

import com.gezgin.common.security.JwtAccessTokenIssuer;
import com.gezgin.common.security.SessionStateChecker;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.identity.IdentityInputs.DeviceInput;
import com.gezgin.identity.IdentityRepository.AccountRecord;
import com.gezgin.identity.IdentityRepository.SessionRecord;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sessions and tokens (BR-16.7 to BR-16.9, D-024, D-047). A session is a family of refresh token
 * generations; the family id is the {@code sid} claim of its access tokens. Rotation inserts the
 * next generation and marks the old one rotated, so an old token that is presented again is
 * recognized as reuse.
 */
@Service
class SessionService implements SessionStateChecker {

    /** Freshly issued credentials of one session generation. */
    record IssuedSession(String accessToken, Instant accessTokenExpiresAt, String refreshToken,
            Instant refreshTokenExpiresAt) {

        @Override
        public String toString() {
            return "IssuedSession[...]";
        }
    }

    private final IdentityRepository repository;
    private final JwtAccessTokenIssuer tokens;
    private final RuntimeSettings settings;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    SessionService(IdentityRepository repository, JwtAccessTokenIssuer tokens, RuntimeSettings settings, Clock clock,
            ApplicationEventPublisher events) {
        this.events = events;
        this.repository = repository;
        this.tokens = tokens;
        this.settings = settings;
        this.clock = clock;
    }

    /** Starts a new session (a new family) for the account, recording the device. */
    @Transactional
    IssuedSession start(AccountRecord account, DeviceInput device) {
        String label = device == null ? null : device.label();
        DevicePlatform platform = device == null ? null : device.platform();
        return insertGeneration(account, UUID.randomUUID(), label, platform, null);
    }

    /** Continues a family with the next generation; the caller holds the lock on the previous row. */
    IssuedSession rotate(AccountRecord account, SessionRecord previous) {
        Instant now = clock.instant();
        repository.markRotated(previous.id(), now);
        return insertGeneration(account, previous.familyId(), previous.deviceLabel(), previous.platform(),
                previous.pushToken());
    }

    private IssuedSession insertGeneration(AccountRecord account, UUID familyId, String label,
            DevicePlatform platform, String pushToken) {
        Instant now = clock.instant();
        String refreshToken = SecureTokens.newRefreshToken();
        Instant refreshExpires = now.plus(Duration.ofDays(settings.get(Settings.AUTH_REFRESH_TOKEN_DAYS)));
        repository.insertSession(UUID.randomUUID(), account.id(), familyId, SecureTokens.sha256Hex(refreshToken),
                label, platform, pushToken, now, refreshExpires);
        Instant accessExpires = now.plus(Duration.ofMinutes(settings.get(Settings.AUTH_ACCESS_TOKEN_MINUTES)));
        String accessToken = tokens.issue(account.id(), familyId, account.role().name(), accessExpires);
        return new IssuedSession(accessToken, accessExpires, refreshToken, refreshExpires);
    }

    /** Revokes the whole family: every generation, with its push token (BR-16.8, BR-16.9). */
    void revokeFamily(UUID familyId) {
        repository.revokeFamily(familyId, clock.instant());
        events.publishEvent(new SessionsRevoked(null, familyId, null));
    }

    /** Revokes every session of the user except one family (BR-16.10). */
    void revokeOthers(UUID userId, UUID keepFamily) {
        repository.revokeUserSessionsExcept(userId, keepFamily, clock.instant());
        events.publishEvent(new SessionsRevoked(userId, null, keepFamily));
    }

    void revokeAll(UUID userId) {
        repository.revokeAllUserSessions(userId, clock.instant());
        events.publishEvent(new SessionsRevoked(userId, null, null));
    }

    /** The per-request check of D-047, called by the security chain for every bearer token. */
    @Override
    public Optional<String> activeRole(UUID userId, UUID sessionId) {
        return repository.activeRole(userId, sessionId);
    }
}
