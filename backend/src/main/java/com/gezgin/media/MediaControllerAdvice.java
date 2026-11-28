package com.gezgin.media;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.web.CorrelationIdFilter;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps typed and unexpected failures of {@link MediaController} to the JSON bodies of API_CONTRACT section 8. */
@RestControllerAdvice(assignableTypes = MediaController.class)
class MediaControllerAdvice {

    private static final Logger LOG = LoggerFactory.getLogger(MediaControllerAdvice.class);

    @ExceptionHandler(GezginException.class)
    ResponseEntity<Map<String, Object>> typed(GezginException e) {
        return MediaRestErrors.entity(e);
    }

    /** Anything unexpected: a fixed body and the correlation id in the log, never the cause in the response. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> unexpected(Exception e) {
        String correlationId = CorrelationIdFilter.current();
        LOG.error("Unhandled exception in a media request [correlationId={}]", correlationId, e);
        return MediaRestErrors.entity(new GezginException(ErrorCode.INTERNAL_ERROR, "Internal error",
                Map.of("correlationId", correlationId)));
    }
}
