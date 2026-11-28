package com.gezgin.media;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

/**
 * The failure body of the REST media endpoints (API_CONTRACT section 8): HTTP status per error code and a JSON
 * body that holds only the code and its structured details, never internal text.
 */
final class MediaRestErrors {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private MediaRestErrors() {}

    static HttpStatus statusOf(ErrorCode code) {
        return switch (code) {
            case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
            case MEDIA_INVALID, VALIDATION_FAILED -> HttpStatus.BAD_REQUEST;
            case FORBIDDEN, ACCOUNT_SUSPENDED -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case MEDIA_TOO_LARGE -> HttpStatus.CONTENT_TOO_LARGE;
            case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }

    static Map<String, Object> body(ErrorCode code, Map<String, Object> details) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code.name());
        body.putAll(details);
        return body;
    }

    /** The response entity for a typed failure. */
    static ResponseEntity<Map<String, Object>> entity(GezginException exception) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(statusOf(exception.code()))
                .contentType(MediaType.APPLICATION_JSON);
        Object retryAfter = exception.details().get("retryAfterSeconds");
        if (retryAfter != null) {
            builder.header("Retry-After", String.valueOf(retryAfter));
        }
        return builder.body(body(exception.code(), exception.details()));
    }

    /** Writes the failure from a servlet filter, where no controller advice applies. */
    static void write(HttpServletResponse response, GezginException exception) throws IOException {
        response.setStatus(statusOf(exception.code()).value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        Object retryAfter = exception.details().get("retryAfterSeconds");
        if (retryAfter != null) {
            response.setHeader("Retry-After", String.valueOf(retryAfter));
        }
        response.getOutputStream().write(
                JSON.writeValueAsString(body(exception.code(), exception.details())).getBytes(StandardCharsets.UTF_8));
    }
}
