package com.gezgin.common.security;

import com.gezgin.common.web.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

/**
 * Answers an unauthenticated request with HTTP 401. The REST media endpoints (API_CONTRACT section 8) get the JSON
 * body {@code {"code":"UNAUTHENTICATED"}}; every other denied path gets an empty 401, as before.
 */
final class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final byte[] MEDIA_BODY = "{\"code\":\"UNAUTHENTICATED\"}".getBytes(StandardCharsets.UTF_8);

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        if (RequestPaths.routed(request).startsWith("/api/media")) {
            response.setContentType("application/json");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getOutputStream().write(MEDIA_BODY);
        }
    }
}
