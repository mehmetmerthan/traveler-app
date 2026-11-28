package com.gezgin.media;

import com.gezgin.common.security.AuthenticatedUser;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contract stubs of the REST media surface (API_CONTRACT section 8): the upload
 * {@code POST /api/media} and the download {@code GET /api/media/files/{key}}. Both are
 * opened in the security chain and answer HTTP 401 with a JSON body for anonymous callers and
 * HTTP 501 {@code NOT_IMPLEMENTED} for authenticated ones until P2-05 implements them.
 */
@RestController
class MediaController {

    @PostMapping(path = "/api/media", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Map<String, Object>> upload() {
        return stub();
    }

    @GetMapping(path = "/api/media/files/{key}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Map<String, Object>> download(@PathVariable String key) {
        return stub();
    }

    private static ResponseEntity<Map<String, Object>> stub() {
        if (!isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("code", "UNAUTHENTICATED"));
        }
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).body(Map.of("code", "NOT_IMPLEMENTED"));
    }

    private static boolean isAuthenticated() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedUser;
    }
}
