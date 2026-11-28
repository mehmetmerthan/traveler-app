package com.gezgin.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads {@code Authorization: Bearer <token>}. A valid token authenticates the request; a
 * missing, invalid or expired token leaves it anonymous and never produces an HTTP error:
 * GraphQL answers HTTP 200 and the deny-by-default check returns {@code UNAUTHENTICATED}
 * (API_CONTRACT sections 3 and 5).
 */
final class BearerTokenFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";

    private final AccessTokenVerifier verifier;

    BearerTokenFilter(AccessTokenVerifier verifier) {
        this.verifier = verifier;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.regionMatches(true, 0, PREFIX, 0, PREFIX.length())) {
            verifier.verify(header.substring(PREFIX.length()).trim()).ifPresent(BearerTokenFilter::authenticate);
        }
        chain.doFilter(request, response);
    }

    private static void authenticate(AuthenticatedUser user) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UserAuthentication(user));
        SecurityContextHolder.setContext(context);
    }

    /** Authentication carrying the verified user. */
    static final class UserAuthentication extends AbstractAuthenticationToken {

        private final transient AuthenticatedUser user;

        UserAuthentication(AuthenticatedUser user) {
            super(List.of(new SimpleGrantedAuthority("ROLE_" + user.role())));
            this.user = user;
            setAuthenticated(true);
        }

        @Override
        public Object getCredentials() {
            return "";
        }

        @Override
        public Object getPrincipal() {
            return user;
        }
    }
}
