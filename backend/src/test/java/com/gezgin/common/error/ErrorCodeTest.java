package com.gezgin.common.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ErrorCodeTest {

    /** The codes of API_CONTRACT section 5; adding one is a contract change. */
    private static final List<String> CONTRACT_CODES = List.of(
            "UNAUTHENTICATED", "INVALID_CREDENTIALS", "EMAIL_NOT_VERIFIED", "ACCOUNT_SUSPENDED", "FORBIDDEN",
            "NOT_FOUND", "VALIDATION_FAILED", "USERNAME_TAKEN", "EMAIL_TAKEN", "INVALID_CODE", "CODE_EXPIRED",
            "TOO_MANY_ATTEMPTS", "RATE_LIMITED", "LOCATION_REQUIRED", "LOCATION_INACCURATE", "TOO_FAR_FROM_PLACE",
            "PLACE_NOT_FOUND", "MEDIA_INVALID", "MEDIA_TOO_LARGE", "NOT_IMPLEMENTED", "INTERNAL_ERROR");

    @Test
    void enumMatchesTheContractCatalog() {
        assertThat(Arrays.stream(ErrorCode.values()).map(Enum::name)).containsExactlyElementsOf(CONTRACT_CODES);
    }

    @Test
    void typedExceptionsCarryCodeAndDetails() {
        assertThat(new RateLimitedException(30).code()).isEqualTo(ErrorCode.RATE_LIMITED);
        assertThat(new RateLimitedException(30).details()).containsEntry("retryAfterSeconds", 30L);
        assertThat(new NotImplementedException("x").code()).isEqualTo(ErrorCode.NOT_IMPLEMENTED);
        assertThat(new UnauthenticatedException().code()).isEqualTo(ErrorCode.UNAUTHENTICATED);
        assertThat(new ForbiddenException("no").code()).isEqualTo(ErrorCode.FORBIDDEN);
        assertThat(new NotFoundException("gone").code()).isEqualTo(ErrorCode.NOT_FOUND);
        assertThat(new GezginException(ErrorCode.TOO_FAR_FROM_PLACE, "far", Map.of("distanceMeters", 500)).details())
                .containsEntry("distanceMeters", 500);
    }

    @Test
    void validationFailedExposesFieldRulePairs() {
        ValidationFailedException e = new ValidationFailedException("caption", "Size");
        assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThat(e.details()).containsEntry("fields", List.of(Map.of("field", "caption", "rule", "Size")));
    }
}
