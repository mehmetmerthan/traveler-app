package com.gezgin.identity;

import com.gezgin.common.config.GezginProperties;
import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.i18n.Language;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.common.web.ClientRequest;
import com.gezgin.identity.IdentityInputs.RegisterInput;
import com.gezgin.identity.IdentityRepository.AccountRecord;
import com.gezgin.identity.Payloads.CodeRequestPayload;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registration and the operations that email a code (BR-16.1 to BR-16.6, BR-16.10). Unknown emails
 * and ineligible accounts get exactly the same answer as eligible ones (BR-16.3).
 */
@Service
class RegistrationService {

    /**
     * Usernames nobody may take (BR-16.2). Compared after removing {@code .} and {@code _}, so
     * {@code ad.min} and {@code sys_tem} are rejected as well.
     */
    static final List<String> RESERVED_USERNAMES = List.of(
            "admin", "administrator", "root", "system", "support", "help", "gezgin", "moderator", "mod",
            "staff", "official", "team", "security", "abuse", "postmaster", "webmaster", "noreply",
            "info", "contact", "api", "www", "mail", "null", "undefined", "anonymous", "yonetici", "destek");

    private final IdentityRepository repository;
    private final PasswordHasher hasher;
    private final VerificationCodes codes;
    private final AuthRateLimits limits;
    private final RuntimeSettings settings;
    private final ApplicationEventPublisher events;
    private final GezginProperties properties;
    private final Clock clock;

    RegistrationService(IdentityRepository repository, PasswordHasher hasher, VerificationCodes codes,
            AuthRateLimits limits, RuntimeSettings settings, ApplicationEventPublisher events,
            GezginProperties properties, Clock clock) {
        this.repository = repository;
        this.hasher = hasher;
        this.codes = codes;
        this.limits = limits;
        this.settings = settings;
        this.events = events;
        this.properties = properties;
        this.clock = clock;
    }

    /** BR-16.1 to BR-16.6: account, profile and zeroed stats in one transaction, then a verification code. */
    @Transactional
    CodeRequestPayload register(RegisterInput input) {
        Optional<String> address = ClientRequest.address();
        limits.registration(address);
        if (!input.password().equals(input.passwordConfirmation())) {
            throw new ValidationFailedException("passwordConfirmation", "Mismatch");
        }
        if (isReserved(input.username())) {
            throw new ValidationFailedException("username", "Reserved");
        }
        if (repository.usernameExists(input.username())) {
            throw new GezginException(ErrorCode.USERNAME_TAKEN, "Username is taken");
        }
        if (repository.emailExists(input.email())) {
            throw new GezginException(ErrorCode.EMAIL_TAKEN, "Email is taken");
        }
        UUID id = UUID.randomUUID();
        Language language = ClientRequest.preferredLanguage().orElse(properties.defaultLanguage());
        try {
            repository.insertAccount(id, input.email(), input.username(), hasher.hash(input.password()), Role.USER,
                    null, input.firstName(), input.lastName(), language, clock.instant());
        } catch (DataIntegrityViolationException e) {
            throw duplicate(e);
        }
        // After the insert, so a lost duplicate race answers EMAIL_TAKEN; a limit failure rolls the account back.
        limits.codeRequest(CodePurpose.EMAIL_VERIFY, input.email(), address);
        announceCode(id, input.email(), CodePurpose.EMAIL_VERIFY, language);
        return payload(input.email());
    }

    /** Emails a new verification code when the account exists and is unverified; answers alike otherwise. */
    @Transactional
    CodeRequestPayload resendVerificationCode(String email) {
        limits.codeRequest(CodePurpose.EMAIL_VERIFY, email, ClientRequest.address());
        repository.findAccountByEmail(email)
                .filter(account -> !account.verified() && !account.suspended())
                .ifPresent(account -> announceCode(account.id(), email, CodePurpose.EMAIL_VERIFY, account.language()));
        return payload(email);
    }

    /** Emails a password reset code when an active account exists; answers alike otherwise. */
    @Transactional
    CodeRequestPayload requestPasswordReset(String email) {
        limits.codeRequest(CodePurpose.PASSWORD_RESET, email, ClientRequest.address());
        repository.findAccountByEmail(email)
                .filter(account -> !account.suspended())
                .ifPresent((AccountRecord account) ->
                        announceCode(account.id(), email, CodePurpose.PASSWORD_RESET, account.language()));
        return payload(email);
    }

    static boolean isReserved(String normalizedUsername) {
        String squashed = normalizedUsername.replace(".", "").replace("_", "");
        return RESERVED_USERNAMES.contains(normalizedUsername) || RESERVED_USERNAMES.contains(squashed);
    }

    private void announceCode(UUID userId, String email, CodePurpose purpose, Language language) {
        String code = codes.issue(userId, purpose);
        events.publishEvent(new IdentityMailer.CodeIssued(
                email, purpose, code, language, settings.get(Settings.AUTH_CODE_TTL_MINUTES)));
    }

    private CodeRequestPayload payload(String email) {
        return new CodeRequestPayload(email, settings.get(Settings.AUTH_CODE_RESEND_COOLDOWN_SECONDS),
                settings.get(Settings.AUTH_CODE_TTL_MINUTES));
    }

    /** Maps the database constraint (the final guard against concurrent duplicates) to its error code. */
    private static RuntimeException duplicate(DataIntegrityViolationException e) {
        String message = String.valueOf(NestedExceptionUtils.getMostSpecificCause(e).getMessage());
        if (message.contains("uq_user_account_username")) {
            return new GezginException(ErrorCode.USERNAME_TAKEN, "Username is taken");
        }
        if (message.contains("uq_user_account_email")) {
            return new GezginException(ErrorCode.EMAIL_TAKEN, "Email is taken");
        }
        return e;
    }
}
