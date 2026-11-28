package com.gezgin.common.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The path of a request as the application routes it: percent-decoded, normalized and without path parameters.
 * Route-specific protections (size limits, rate limits, JSON 401 bodies) must compare this value and never the raw
 * {@code getRequestURI()}, which still holds escapes such as {@code /api/%6dedia} that routing decodes.
 */
public final class RequestPaths {

    private RequestPaths() {}

    public static String routed(HttpServletRequest request) {
        String servletPath = request.getServletPath() == null ? "" : request.getServletPath();
        String pathInfo = request.getPathInfo() == null ? "" : request.getPathInfo();
        return servletPath + pathInfo;
    }
}
