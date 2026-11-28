package com.gezgin.media;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.error.RateLimitedException;
import com.gezgin.common.ratelimit.RateLimiter;
import com.gezgin.common.security.AuthenticatedUser;
import com.gezgin.common.web.ClientRequest;
import com.gezgin.common.web.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Guards {@code POST /api/media} before the multipart body is read. It runs after the security chain (an
 * anonymous call never gets here: the chain answers 401), and refuses a call without touching the body when
 *
 * <ul>
 *   <li>the client address or the user started too many uploads this hour (429, per address first, D-050), or
 *   <li>the declared {@code Content-Length} is larger than the file limit plus the multipart framing allowance (413).
 * </ul>
 *
 * A body without a declared length (chunked) is stopped by the multipart parser at its fixed ceiling
 * ({@code spring.servlet.multipart.max-request-size}), which the advice turns into the same 413.
 */
@Component
@Order(0)
class MediaUploadFilter extends OncePerRequestFilter {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final RateLimiter limiter;
    private final MediaUploadLimits limits;
    private final MediaProperties properties;

    MediaUploadFilter(RateLimiter limiter, MediaUploadLimits limits, MediaProperties properties) {
        this.limiter = limiter;
        this.limits = limits;
        this.properties = properties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !HttpMethod.POST.matches(request.getMethod()) || !"/api/media".equals(RequestPaths.routed(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            MediaRestErrors.write(response, new GezginException(ErrorCode.UNAUTHENTICATED, "Authentication required"));
            return;
        }
        try {
            ClientRequest.address().ifPresent(address ->
                    limiter.hit("media-ip:" + address, properties.upload().perAddressPerHour(), WINDOW));
            limiter.hit("media-user:" + user.userId(), properties.upload().perUserPerHour(), WINDOW);
        } catch (RateLimitedException e) {
            MediaRestErrors.write(response, e);
            return;
        }
        if (request.getContentLengthLong() > limits.maxBodyBytes()) {
            MediaRestErrors.write(response, tooLarge(limits.maxFileBytes()));
            return;
        }
        chain.doFilter(request, response);
    }

    static GezginException tooLarge(long maxBytes) {
        return new GezginException(ErrorCode.MEDIA_TOO_LARGE, "Image is too large", Map.of("maxBytes", maxBytes));
    }
}
