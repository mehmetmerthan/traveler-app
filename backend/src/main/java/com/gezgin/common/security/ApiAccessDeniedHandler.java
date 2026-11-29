package com.gezgin.common.security;

import com.gezgin.common.web.RequestPaths;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;

/**
 * Answers an authenticated request that the chain refuses. The development tools ({@code /dev/**}, only registered in the {@code dev}
 * profile) get a plain 403 written here; the default handler calls {@code sendError}, and the error dispatch is itself denied by the
 * chain, which would turn the status into 401. Every other path keeps the default handler.
 */
final class ApiAccessDeniedHandler implements AccessDeniedHandler {

    private final AccessDeniedHandler fallback = new AccessDeniedHandlerImpl();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException, ServletException {
        if (RequestPaths.routed(request).startsWith("/dev/")) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        fallback.handle(request, response, exception);
    }
}
