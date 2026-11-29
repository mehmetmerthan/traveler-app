package com.gezgin.identity;

import com.gezgin.common.config.GezginProperties;
import com.gezgin.identity.IdentityRepository.AccountRecord;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Creates the initial administrator at startup from configuration (BR-16.13). Idempotent: an
 * existing verified account with the configured email is only promoted, its password
 * is never overwritten; an unverified one stops startup. The password is never logged.
 */
@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(AdminBootstrap.class);
    /** Longer than the 8 characters of an ordinary account (BR-16.4): this account can suspend users and read the audit log. */
    static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_PASSWORD_LENGTH = 128;

    private final AuthProperties properties;
    private final GezginProperties gezgin;
    private final IdentityRepository repository;
    private final PasswordHasher hasher;
    private final TransactionTemplate transaction;
    private final Clock clock;

    AdminBootstrap(AuthProperties properties, GezginProperties gezgin, IdentityRepository repository,
            PasswordHasher hasher, TransactionTemplate transaction, Clock clock) {
        this.properties = properties;
        this.gezgin = gezgin;
        this.repository = repository;
        this.hasher = hasher;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        AuthProperties.Admin admin = properties.admin();
        if (admin.configured()) {
            ensureAdmin(admin.email(), admin.username(), admin.password());
        }
    }

    /**
     * Makes sure a verified ADMIN account exists for the email.
     *
     * @throws IllegalStateException when the configuration is incomplete or the username belongs to another account
     */
    void ensureAdmin(String email, String username, String password) {
        if (email == null || email.isBlank() || username == null || username.isBlank()
                || password == null || password.length() < MIN_PASSWORD_LENGTH
                || password.length() > MAX_PASSWORD_LENGTH || !password.matches(IdentityInputs.PASSWORD_RULE)) {
            throw new IllegalStateException("gezgin.auth.admin needs an email, a username and a password of at"
                    + " least " + MIN_PASSWORD_LENGTH + " characters (at most " + MAX_PASSWORD_LENGTH
                    + ") with a letter and a digit (BR-16.4)");
        }
        String normalizedEmail = email.strip().toLowerCase(Locale.ROOT);
        String normalizedUsername = username.strip().toLowerCase(Locale.ROOT);
        try {
            transaction.executeWithoutResult(status -> apply(normalizedEmail, normalizedUsername, password));
        } catch (DataIntegrityViolationException e) {
            // Another instance created the account at the same moment; make sure its role is right.
            transaction.executeWithoutResult(status -> apply(normalizedEmail, normalizedUsername, password));
        }
    }

    private void apply(String email, String username, String password) {
        Instant now = clock.instant();
        Optional<AccountRecord> existing = repository.findAccountByEmail(email);
        if (existing.isPresent()) {
            AccountRecord account = existing.get();
            if (!account.verified()) {
                // Never promote an account whose mailbox was not proven: whoever registered the address first would become admin.
                throw new IllegalStateException("An unverified account already uses the configured administrator"
                        + " email; verify or delete it before starting the application");
            }
            if (account.role() != Role.ADMIN) {
                repository.setRole(account.id(), Role.ADMIN, now);
            }
            LOG.info("Administrator account ensured (existing account)");
            return;
        }
        if (repository.usernameExists(username)) {
            throw new IllegalStateException("The configured administrator username belongs to another account");
        }
        repository.insertAccount(UUID.randomUUID(), email, username, hasher.hash(password), Role.ADMIN, now,
                "Gezgin", "Admin", gezgin.defaultLanguage(), now);
        LOG.info("Administrator account created");
    }
}
