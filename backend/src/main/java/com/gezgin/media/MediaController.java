package com.gezgin.media;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.security.CurrentUser;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.util.WebUtils;

/**
 * The REST media surface (API_CONTRACT section 8): {@code POST /api/media} and {@code GET /api/media/files/{key}}.
 * Both need a bearer token (the security chain answers 401 with a JSON body before this code runs). The controller
 * only translates HTTP; the rules live in {@link MediaService}.
 */
@RestController
class MediaController {

    private final MediaService media;
    private final MediaUploadLimits limits;

    MediaController(MediaService media, MediaUploadLimits limits) {
        this.media = media;
        this.limits = limits;
    }

    @PostMapping(path = "/api/media")
    ResponseEntity<Map<String, Object>> upload(HttpServletRequest request) throws IOException, ServletException {
        UUID userId = CurrentUser.require().userId();
        MultipartHttpServletRequest multipart = WebUtils.getNativeRequest(request, MultipartHttpServletRequest.class);
        if (multipart == null) {
            throw invalid("The request is not a multipart upload");
        }
        Collection<Part> parts = multipart.getParts();
        if (parts.size() != 1) {
            throw invalid("Exactly one part named file is required");
        }
        Part part = parts.iterator().next();
        if (!"file".equals(part.getName()) || part.getSubmittedFileName() == null) {
            throw invalid("Exactly one part named file is required");
        }
        long maxBytes = limits.maxFileBytes();
        if (part.getSize() > maxBytes) {
            throw MediaUploadFilter.tooLarge(maxBytes);
        }
        byte[] content;
        try (InputStream in = part.getInputStream()) {
            content = in.readNBytes((int) maxBytes + 1);
        }
        if (content.length > maxBytes) {
            throw MediaUploadFilter.tooLarge(maxBytes);
        }
        PhotoView photo = media.upload(userId, content);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", photo.id().toString());
        body.put("url", photo.url());
        body.put("thumbnailUrl", photo.thumbnailUrl());
        body.put("width", photo.width());
        body.put("height", photo.height());
        return ResponseEntity.status(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    /**
     * Download access decision (ARCHITECTURE section 6): a valid bearer token is required and the visibility of the
     * owning content is checked on every request, so a URL that was once handed out stops working when the content
     * is no longer visible to the caller. Keys are 256-bit random values and never derived from content.
     */
    @GetMapping("/api/media/files/{key}")
    ResponseEntity<?> download(@PathVariable String key) {
        UUID viewerId = CurrentUser.require().userId();
        return media.download(viewerId, key)
                .<ResponseEntity<?>>map(file -> ResponseEntity.ok()
                        .contentType(MediaType.IMAGE_JPEG)
                        .contentLength(file.content().length)
                        .header("X-Content-Type-Options", "nosniff")
                        .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                        // Private: shared caches must not keep a file that is visible only to some users.
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                        .body(file.content()))
                .orElseGet(() -> MediaRestErrors.entity(new GezginException(ErrorCode.NOT_FOUND, "No such file")));
    }

    private static GezginException invalid(String message) {
        return new GezginException(ErrorCode.MEDIA_INVALID, message);
    }
}
