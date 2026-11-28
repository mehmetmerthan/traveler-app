package com.gezgin.identity;

import jakarta.validation.GroupSequence;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Locale;

/**
 * Typed GraphQL inputs of the identity contract with their validation (D-046 limits). Text that the
 * contract normalizes (names, email, username, login) is normalized in the constructor, so the
 * constraints see the trimmed value. Passwords and codes are never altered.
 *
 * <p>Length checks run first ({@link Length} group): a pattern is only evaluated on input that already
 * fits its size limit. Every regular expression here is linear (no nested or overlapping quantifiers).
 */
final class IdentityInputs {

    /** Group of the size constraints; validated before everything else. */
    interface Length {}

    /** Local part, then a domain with at least one dot; no group repetition, so it is linear and cannot overflow the stack. */
    static final String EMAIL_REGEX = "^[^@\\s]+@[^@\\s.][^@\\s]*\\.[^@\\s.]{2,}$";
    /** At least one letter and one digit (BR-16.4); {@code (?s)} so line breaks do not defeat the lookaheads. */
    static final String PASSWORD_RULE = "(?s)(?=.*\\p{L})(?=.*\\p{Nd}).*";

    private IdentityInputs() {}

    static String strip(String value) {
        return value == null ? null : value.strip();
    }

    static String lower(String value) {
        return value == null ? null : value.strip().toLowerCase(Locale.ROOT);
    }

    record DeviceInput(@Size(max = 100) String label, DevicePlatform platform) {
        DeviceInput {
            label = strip(label);
        }
    }

    @GroupSequence({Length.class, RegisterInput.class})
    record RegisterInput(
            @NotBlank @Size(max = 50, groups = Length.class) String firstName,
            @NotBlank @Size(max = 50, groups = Length.class) String lastName,
            @NotNull @Size(max = 64, groups = Length.class) @Pattern(regexp = AccountDirectory.USERNAME_REGEX) String username,
            @NotNull @Size(max = 254, groups = Length.class) @Pattern(regexp = EMAIL_REGEX) String email,
            @NotNull @Size(min = 8, max = 128, groups = Length.class) @Pattern(regexp = PASSWORD_RULE) String password,
            @NotNull @Size(max = 128, groups = Length.class) String passwordConfirmation) {
        RegisterInput {
            firstName = strip(firstName);
            lastName = strip(lastName);
            username = lower(username);
            email = lower(email);
        }

        @Override
        public String toString() {
            return "RegisterInput[...]";
        }
    }

    @GroupSequence({Length.class, VerifyEmailInput.class})
    record VerifyEmailInput(
            @NotNull @Size(max = 254, groups = Length.class) @Pattern(regexp = EMAIL_REGEX) String email,
            @NotNull @Size(max = 6, groups = Length.class) @Pattern(regexp = "\\d{6}") String code,
            @Valid DeviceInput device) {
        VerifyEmailInput {
            email = lower(email);
        }

        @Override
        public String toString() {
            return "VerifyEmailInput[...]";
        }
    }

    @GroupSequence({Length.class, ResendVerificationCodeInput.class})
    record ResendVerificationCodeInput(
            @NotNull @Size(max = 254, groups = Length.class) @Pattern(regexp = EMAIL_REGEX) String email) {
        ResendVerificationCodeInput {
            email = lower(email);
        }
    }

    record LoginInput(
            @NotBlank @Size(max = 254) String login,
            @NotNull @Size(min = 1, max = 128) String password,
            @Valid DeviceInput device) {
        LoginInput {
            login = lower(login);
        }

        @Override
        public String toString() {
            return "LoginInput[...]";
        }
    }

    record RefreshSessionInput(@NotBlank @Size(max = 256) String refreshToken) {
        @Override
        public String toString() {
            return "RefreshSessionInput[...]";
        }
    }

    record LogoutInput(@NotBlank @Size(max = 256) String refreshToken) {
        @Override
        public String toString() {
            return "LogoutInput[...]";
        }
    }

    @GroupSequence({Length.class, RequestPasswordResetInput.class})
    record RequestPasswordResetInput(
            @NotNull @Size(max = 254, groups = Length.class) @Pattern(regexp = EMAIL_REGEX) String email) {
        RequestPasswordResetInput {
            email = lower(email);
        }
    }

    @GroupSequence({Length.class, ResetPasswordInput.class})
    record ResetPasswordInput(
            @NotNull @Size(max = 254, groups = Length.class) @Pattern(regexp = EMAIL_REGEX) String email,
            @NotNull @Size(max = 6, groups = Length.class) @Pattern(regexp = "\\d{6}") String code,
            @NotNull @Size(min = 8, max = 128, groups = Length.class) @Pattern(regexp = PASSWORD_RULE)
                    String newPassword,
            @Valid DeviceInput device) {
        ResetPasswordInput {
            email = lower(email);
        }

        @Override
        public String toString() {
            return "ResetPasswordInput[...]";
        }
    }

    @GroupSequence({Length.class, ChangePasswordInput.class})
    record ChangePasswordInput(
            @NotNull @Size(min = 1, max = 128, groups = Length.class) String currentPassword,
            @NotNull @Size(min = 8, max = 128, groups = Length.class) @Pattern(regexp = PASSWORD_RULE)
                    String newPassword) {
        @Override
        public String toString() {
            return "ChangePasswordInput[...]";
        }
    }

    record DeleteAccountInput(@NotNull @Size(min = 1, max = 128) String password) {
        @Override
        public String toString() {
            return "DeleteAccountInput[...]";
        }
    }
}
