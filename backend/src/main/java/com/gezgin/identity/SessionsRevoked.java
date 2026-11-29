package com.gezgin.identity;

import java.util.UUID;

/**
 * Published inside the transaction that revoked sessions (sign-out, refresh token reuse, password reset or change), so that
 * modules holding per-session data, such as the push tokens of the notification module (BR-16.9), can remove it in the same
 * transaction.
 *
 * @param userId the account whose sessions ended, or null when {@code familyId} names the one family that ended
 * @param familyId the one session family that ended, or null when several did
 * @param exceptFamilyId when {@code familyId} is null: the family of the account that stays signed in, or null when every
 *     session of the account ended
 */
public record SessionsRevoked(UUID userId, UUID familyId, UUID exceptFamilyId) {}
