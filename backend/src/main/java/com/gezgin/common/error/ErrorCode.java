package com.gezgin.common.error;

/**
 * Every error code of API_CONTRACT section 5. Codes are stable and part of the contract:
 * adding one is a contract change.
 */
public enum ErrorCode {
    UNAUTHENTICATED,
    INVALID_CREDENTIALS,
    EMAIL_NOT_VERIFIED,
    ACCOUNT_SUSPENDED,
    FORBIDDEN,
    NOT_FOUND,
    VALIDATION_FAILED,
    USERNAME_TAKEN,
    EMAIL_TAKEN,
    INVALID_CODE,
    CODE_EXPIRED,
    TOO_MANY_ATTEMPTS,
    RATE_LIMITED,
    LOCATION_REQUIRED,
    LOCATION_INACCURATE,
    TOO_FAR_FROM_PLACE,
    PLACE_NOT_FOUND,
    MEDIA_INVALID,
    MEDIA_TOO_LARGE,
    NOT_IMPLEMENTED,
    INTERNAL_ERROR
}
