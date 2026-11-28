package com.gezgin.identity;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.error.UnauthenticatedException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.identity.Payloads.AccountView;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The public face of identity for other modules (profile): reads the account view and changes the
 * one account field that profile editing touches, the username. The rules stay here, next to registration,
 * so both paths enforce the same uniqueness and reserved-word rules (BR-16.2).
 */
@Service
public class AccountDirectory {

    /** The username grammar (BR-16.2, D-046), shared by registration and profile editing. */
    public static final String USERNAME_REGEX = "[a-z0-9._]{3,20}";

    private final IdentityRepository repository;
    private final Clock clock;

    AccountDirectory(IdentityRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** The owner's view of the account. */
    @Transactional(readOnly = true)
    public Optional<AccountView> view(UUID userId) {
        return repository.findAccountById(userId).map(AuthService::view);
    }

    /** Same as {@link #view} for a caller whose token was already verified: a missing account is a stale token. */
    @Transactional(readOnly = true)
    public AccountView require(UUID userId) {
        return view(userId).orElseThrow(UnauthenticatedException::new);
    }

    /**
     * Changes the username of an account. {@code normalizedUsername} is already trimmed, lowercase and
     * matches {@code [a-z0-9._]{3,20}}. Sending the current name is not an error. The unique index on
     * {@code lower(username)} is the final guard, also against a concurrent change.
     *
     * @throws ValidationFailedException for a reserved word
     * @throws GezginException {@code USERNAME_TAKEN} when another account has the name
     */
    @Transactional
    public void changeUsername(UUID userId, String normalizedUsername) {
        AccountView current = require(userId);
        if (current.username().equals(normalizedUsername)) {
            return;
        }
        if (RegistrationService.isReserved(normalizedUsername)) {
            throw new ValidationFailedException("username", "Reserved");
        }
        if (repository.usernameExists(normalizedUsername)) {
            throw taken();
        }
        try {
            repository.setUsername(userId, normalizedUsername, clock.instant());
        } catch (DataIntegrityViolationException e) {
            String message = String.valueOf(NestedExceptionUtils.getMostSpecificCause(e).getMessage());
            if (message.contains("uq_user_account_username")) {
                throw taken();
            }
            throw e;
        }
    }

    private static GezginException taken() {
        return new GezginException(ErrorCode.USERNAME_TAKEN, "Username is taken");
    }
}
