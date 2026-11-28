package com.gezgin.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Static identity configuration (prefix {@code gezgin.auth}). The tunable BR-2 numbers
 * ({@code auth.*}: token lifetimes, code TTL, attempts, cooldown) are runtime settings and are
 * not repeated here; this record holds what BR-2 does not define.
 *
 * @param argon2 Argon2id parameters used for new password hashes
 * @param limits brute-force thresholds (BR-16.12, D-022)
 * @param admin initial administrator (BR-16.13); all three values or none
 */
@Validated
@ConfigurationProperties("gezgin.auth")
public record AuthProperties(
        @Valid @DefaultValue Argon2 argon2,
        @Valid @DefaultValue Limits limits,
        @Valid @DefaultValue Admin admin) {

    /**
     * Argon2id cost (OWASP baseline: 19 MiB, 2 iterations, 1 lane). The parameters are stored in
     * every hash, so changing them never invalidates existing passwords.
     *
     * @param memoryKib memory in KiB
     * @param iterations passes over the memory
     * @param parallelism lanes
     */
    public record Argon2(
            @Min(8) @DefaultValue("19456") int memoryKib,
            @Min(1) @DefaultValue("2") int iterations,
            @Min(1) @DefaultValue("1") int parallelism) {}

    /**
     * Fixed windows of the in-memory limiter. Every count is per window; windows are minutes or
     * hours as the name says.
     *
     * @param loginFailuresPerLogin failed sign-ins for one normalized login before it is blocked
     * @param loginFailuresPerAddress failed sign-ins from one client address before it is blocked
     * @param loginWindowMinutes window of both sign-in limits
     * @param passwordFailuresPerUser wrong current passwords at changePassword and deleteAccount per account
     * @param codeVerifyAttemptsPerEmail code verification attempts per normalized email and purpose
     *     (across all codes, on top of the per-code attempt limit of BR-2)
     * @param codeVerifyAttemptsPerAddress code verification attempts from one client address (IPv6: one /64
     *     network), which also bounds how many per-email entries one address can create
     * @param codeVerifyWindowMinutes window of the verification and password-failure limits
     * @param codeRequestsPerEmailPerHour code emails requested per normalized email and purpose
     * @param codeRequestsPerAddressPerHour code emails requested per client address
     * @param registrationsPerAddressPerHour registrations per client address
     */
    public record Limits(
            @Min(1) @DefaultValue("10") int loginFailuresPerLogin,
            @Min(1) @DefaultValue("50") int loginFailuresPerAddress,
            @Min(1) @DefaultValue("15") int loginWindowMinutes,
            @Min(1) @DefaultValue("10") int passwordFailuresPerUser,
            @Min(1) @DefaultValue("10") int codeVerifyAttemptsPerEmail,
            @Min(1) @DefaultValue("60") int codeVerifyAttemptsPerAddress,
            @Min(1) @DefaultValue("15") int codeVerifyWindowMinutes,
            @Min(1) @DefaultValue("5") int codeRequestsPerEmailPerHour,
            @Min(1) @DefaultValue("30") int codeRequestsPerAddressPerHour,
            @Min(1) @DefaultValue("10") int registrationsPerAddressPerHour) {}

    /**
     * Initial administrator (BR-16.13). Production values come from the environment variables
     * {@code GEZGIN_AUTH_ADMIN_EMAIL}, {@code GEZGIN_AUTH_ADMIN_USERNAME} and
     * {@code GEZGIN_AUTH_ADMIN_PASSWORD}.
     */
    public record Admin(String email, String username, String password) {

        @Override
        public String toString() {
            return "Admin[email=" + email + ", username=" + username + ", password=***]";
        }

        boolean configured() {
            return email != null && !email.isBlank();
        }
    }
}
