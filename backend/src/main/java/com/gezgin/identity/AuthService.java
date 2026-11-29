package com.gezgin.identity;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.error.UnauthenticatedException;
import com.gezgin.common.security.AuthenticatedUser;
import com.gezgin.common.web.ClientRequest;
import com.gezgin.identity.IdentityInputs.ChangePasswordInput;
import com.gezgin.identity.IdentityInputs.DeleteAccountInput;
import com.gezgin.identity.IdentityInputs.LoginInput;
import com.gezgin.identity.IdentityInputs.LogoutInput;
import com.gezgin.identity.IdentityInputs.RefreshSessionInput;
import com.gezgin.identity.IdentityInputs.ResetPasswordInput;
import com.gezgin.identity.IdentityInputs.VerifyEmailInput;
import com.gezgin.identity.IdentityRepository.AccountRecord;
import com.gezgin.identity.IdentityRepository.SessionRecord;
import com.gezgin.identity.Payloads.AccountView;
import com.gezgin.identity.Payloads.AuthPayload;
import com.gezgin.identity.Payloads.SuccessPayload;
import com.gezgin.identity.SessionService.IssuedSession;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sign-in, verification, session refresh, sign-out, password changes and account deletion
 * (BR-16.6 to BR-16.11). Methods that record a failed attempt before throwing (wrong code, token
 * reuse) are {@code noRollbackFor = GezginException.class} so the record is committed; they never
 * write anything else before an exception.
 */
@Service
class AuthService {

    private final IdentityRepository repository;
    private final PasswordHasher hasher;
    private final VerificationCodes codes;
    private final SessionService sessions;
    private final AuthRateLimits limits;
    private final List<AccountDataEraser> erasers;
    private final Clock clock;

    AuthService(IdentityRepository repository, PasswordHasher hasher, VerificationCodes codes,
            SessionService sessions, AuthRateLimits limits, List<AccountDataEraser> erasers, Clock clock) {
        this.repository = repository;
        this.hasher = hasher;
        this.codes = codes;
        this.sessions = sessions;
        this.limits = limits;
        this.erasers = erasers;
        this.clock = clock;
    }

    static AccountView view(AccountRecord account) {
        return new AccountView(account.id(), account.email(), account.username(), account.role(),
                account.verified(), account.firstName(), account.lastName(), account.language(), account.createdAt());
    }

    private static AuthPayload payload(AccountRecord account, IssuedSession session) {
        return new AuthPayload(session.accessToken(), session.accessTokenExpiresAt(), session.refreshToken(),
                session.refreshTokenExpiresAt(), view(account));
    }

    // ---- verification ----------------------------------------------------------------------------

    /** BR-16.6: a correct code verifies the email and starts a session. */
    @Transactional(noRollbackFor = GezginException.class)
    AuthPayload verifyEmail(VerifyEmailInput input) {
        limits.codeAttempt(CodePurpose.EMAIL_VERIFY, input.email(), ClientRequest.address());
        AccountRecord account = repository.findAccountByEmail(input.email())
                .orElseThrow(() -> new GezginException(ErrorCode.INVALID_CODE, "No active code"));
        UUID codeId = codes.verify(account.id(), CodePurpose.EMAIL_VERIFY, input.code());
        requireNotSuspended(account);
        codes.consume(codeId);
        repository.markEmailVerified(account.id(), clock.instant());
        AccountRecord verified = repository.findAccountById(account.id()).orElseThrow();
        return payload(verified, sessions.start(verified, input.device()));
    }

    /** BR-16.10: the code proves the mailbox, so the password changes, the email counts as verified and every session ends. */
    @Transactional(noRollbackFor = GezginException.class)
    AuthPayload resetPassword(ResetPasswordInput input) {
        limits.codeAttempt(CodePurpose.PASSWORD_RESET, input.email(), ClientRequest.address());
        AccountRecord account = repository.findAccountByEmail(input.email())
                .orElseThrow(() -> new GezginException(ErrorCode.INVALID_CODE, "No active code"));
        UUID codeId = codes.verify(account.id(), CodePurpose.PASSWORD_RESET, input.code());
        requireNotSuspended(account);
        codes.consume(codeId);
        Instant now = clock.instant();
        repository.setPasswordHash(account.id(), hasher.hash(input.newPassword()), now);
        repository.markEmailVerified(account.id(), now);
        sessions.revokeAll(account.id());
        AccountRecord updated = repository.findAccountById(account.id()).orElseThrow();
        return payload(updated, sessions.start(updated, input.device()));
    }

    // ---- sign-in and sessions ------------------------------------------------------------------------

    /** BR-16.7. Not transactional as a whole: the slow password check runs before the session is written. */
    AuthPayload login(LoginInput input) {
        Optional<String> address = ClientRequest.address();
        limits.loginAttempt(input.login(), address);
        Optional<AccountRecord> found = input.login().contains("@")
                ? repository.findAccountByEmail(input.login())
                : repository.findAccountByUsername(input.login());
        if (found.isEmpty()) {
            hasher.verifyDecoy(input.password());
            throw invalidCredentials();
        }
        AccountRecord account = found.get();
        limits.loginAttemptForAccount(account.id());
        if (!hasher.matches(input.password(), account.passwordHash())) {
            throw invalidCredentials();
        }
        // A correct password gives the attempt back, also when the account then turns out unverified or suspended.
        limits.loginSucceeded(input.login(), account.id(), address);
        requireNotSuspended(account);
        if (!account.verified()) {
            // The email lets the client open the verification screen when the user signed in with a username.
            throw new GezginException(ErrorCode.EMAIL_NOT_VERIFIED, "Email address is not verified",
                    Map.of("email", account.email()));
        }
        return payload(account, sessions.start(account, input.device()));
    }

    /** BR-16.8: rotation with reuse detection. Two concurrent uses of one token cannot both succeed. */
    @Transactional(noRollbackFor = GezginException.class)
    AuthPayload refreshSession(RefreshSessionInput input) {
        SessionRecord session = repository.lockSessionByRefreshHash(SecureTokens.sha256Hex(input.refreshToken()))
                .orElseThrow(UnauthenticatedException::new);
        Instant now = clock.instant();
        if (session.rotatedAt() != null) {
            // An already used token came back: it was stolen or replayed. End the whole session family.
            sessions.revokeFamily(session.familyId());
            throw new UnauthenticatedException();
        }
        if (session.revokedAt() != null || !now.isBefore(session.expiresAt())) {
            throw new UnauthenticatedException();
        }
        AccountRecord account = repository.findAccountById(session.userId()).orElseThrow(UnauthenticatedException::new);
        requireNotSuspended(account);
        if (!account.verified()) {
            throw new UnauthenticatedException();
        }
        return payload(account, sessions.rotate(account, session));
    }

    /** BR-16.9 and D-047: ends the caller's own session; anything else answers success and changes nothing. */
    @Transactional
    SuccessPayload logout(AuthenticatedUser caller, LogoutInput input) {
        repository.findSessionByRefreshHash(SecureTokens.sha256Hex(input.refreshToken()))
                .filter(session -> session.userId().equals(caller.userId()))
                .ifPresent(session -> sessions.revokeFamily(session.familyId()));
        return new SuccessPayload(true);
    }

    // ---- password change and deletion --------------------------------------------------------------------

    /** BR-16.10: needs the current password, ends every other session and keeps the current one. */
    @Transactional(noRollbackFor = GezginException.class)
    SuccessPayload changePassword(AuthenticatedUser caller, ChangePasswordInput input) {
        AccountRecord account = checkPassword(caller, input.currentPassword());
        repository.setPasswordHash(account.id(), hasher.hash(input.newPassword()), clock.instant());
        sessions.revokeOthers(account.id(), caller.sessionId());
        return new SuccessPayload(true);
    }

    /**
     * BR-16.11: needs the password, then every module erases its data and the account row goes, all in
     * one transaction. The database cascades remove profile, statistics, sessions and codes.
     */
    @Transactional(noRollbackFor = GezginException.class)
    SuccessPayload deleteAccount(AuthenticatedUser caller, DeleteAccountInput input) {
        // The password is verified from a plain read first: a wrong attempt, which anyone with a token can make at any
        // rate, never queues for the deletion lock. The lock and the row lock come after, and the hash is compared again
        // (a password changed meanwhile makes this attempt a wrong password; the client simply tries again).
        AccountRecord read = verifyPassword(caller, input.password());
        erasers.forEach(eraser -> eraser.prepare(caller.userId()));
        AccountRecord account = repository.lockAccount(caller.userId()).orElseThrow(UnauthenticatedException::new);
        if (!account.passwordHash().equals(read.passwordHash())) {
            throw invalidCredentials();
        }
        erasers.forEach(eraser -> eraser.erase(account.id()));
        repository.deleteAccount(account.id());
        return new SuccessPayload(true);
    }

    @Transactional(readOnly = true)
    AccountView me(AuthenticatedUser caller) {
        return repository.findAccountById(caller.userId()).map(AuthService::view)
                .orElseThrow(UnauthenticatedException::new);
    }

    /** Reads the caller's account without locking and checks the password, counting failures against the account. */
    private AccountRecord verifyPassword(AuthenticatedUser caller, String password) {
        limits.passwordCheck(caller.userId());
        AccountRecord account = repository.findAccountById(caller.userId()).orElseThrow(UnauthenticatedException::new);
        if (!hasher.matches(password, account.passwordHash())) {
            throw invalidCredentials();
        }
        limits.passwordCheckSucceeded(account.id());
        return account;
    }

    /** Locks the caller's account and checks the password, counting failures against the account. */
    private AccountRecord checkPassword(AuthenticatedUser caller, String password) {
        limits.passwordCheck(caller.userId());
        AccountRecord account = repository.lockAccount(caller.userId()).orElseThrow(UnauthenticatedException::new);
        if (!hasher.matches(password, account.passwordHash())) {
            throw invalidCredentials();
        }
        limits.passwordCheckSucceeded(account.id());
        return account;
    }

    private static void requireNotSuspended(AccountRecord account) {
        if (account.suspended()) {
            throw new GezginException(ErrorCode.ACCOUNT_SUSPENDED, "Account is suspended");
        }
    }

    private static GezginException invalidCredentials() {
        return new GezginException(ErrorCode.INVALID_CREDENTIALS, "Invalid credentials");
    }
}
