package com.gezgin.common.security;

import com.gezgin.common.error.UnauthenticatedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Access to the authenticated principal of the current request. */
public final class CurrentUser {

    private CurrentUser() {}

    /**
     * @throws UnauthenticatedException when the request is anonymous
     */
    public static AuthenticatedUser require() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return user;
        }
        throw new UnauthenticatedException();
    }
}
