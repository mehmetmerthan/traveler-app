package com.gezgin.media;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

/**
 * Maps multipart parsing failures of {@code POST /api/media} to the JSON bodies of API_CONTRACT section 8. Parsing
 * fails before a controller is chosen, so these handlers cannot be restricted to the media controller; they act on
 * multipart exceptions only, which no other endpoint produces.
 */
@RestControllerAdvice
class MediaRestAdvice {

    private final MediaUploadLimits limits;

    MediaRestAdvice(MediaUploadLimits limits) {
        this.limits = limits;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Map<String, Object>> tooLarge(MaxUploadSizeExceededException e) {
        return MediaRestErrors.entity(MediaUploadFilter.tooLarge(limits.maxFileBytes()));
    }

    @ExceptionHandler(MultipartException.class)
    ResponseEntity<Map<String, Object>> malformed(MultipartException e) {
        return MediaRestErrors.entity(new GezginException(ErrorCode.MEDIA_INVALID, "Malformed multipart request"));
    }
}
