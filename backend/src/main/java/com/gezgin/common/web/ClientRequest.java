package com.gezgin.common.web;

import com.gezgin.common.i18n.Language;
import jakarta.servlet.http.HttpServletRequest;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Facts about the HTTP request being served that domain code needs without depending on the
 * servlet API: the client address and the preferred language.
 */
public final class ClientRequest {

    private ClientRequest() {}

    /**
     * The TCP peer address. Forwarded headers are deliberately not trusted here: behind a reverse
     * proxy, enable Spring's forwarded-header handling so the remote address is already corrected.
     */
    public static Optional<String> address() {
        return current().map(HttpServletRequest::getRemoteAddr).map(ClientRequest::limiterKey);
    }

    /**
     * The form of an address used as a rate-limit key: IPv4 stays as is, IPv4-mapped IPv6 becomes the
     * IPv4 address, and any other IPv6 address becomes its {@code /64} network (an attacker usually
     * controls a whole /64 and could otherwise rotate addresses at will). Text that is not an IP
     * literal is returned unchanged (never resolved through DNS).
     */
    public static String limiterKey(String address) {
        if (address == null) {
            return "unknown";
        }
        try {
            InetAddress parsed = InetAddress.ofLiteral(address.strip());
            if (parsed instanceof Inet6Address v6) {
                byte[] bytes = v6.getAddress();
                return String.format("%02x%02x:%02x%02x:%02x%02x:%02x%02x::/64",
                        bytes[0], bytes[1], bytes[2], bytes[3], bytes[4], bytes[5], bytes[6], bytes[7]);
            }
            return parsed.getHostAddress();
        } catch (IllegalArgumentException e) {
            return address.length() > 64 ? address.substring(0, 64) : address;
        }
    }

    /**
     * The origin the client used to reach this server, for example {@code http://10.0.2.2:58080}: scheme, host and
     * port without a trailing slash. Behind a proxy, enable Spring's forwarded-header handling so the scheme and
     * host are already corrected (see {@link #address()}).
     */
    public static Optional<String> origin() {
        return current().map(request -> {
            int port = request.getServerPort();
            boolean defaultPort = port <= 0 || ("http".equals(request.getScheme()) && port == 80)
                    || ("https".equals(request.getScheme()) && port == 443);
            String host = request.getServerName();
            if (host.indexOf(':') >= 0 && !host.startsWith("[")) {
                host = "[" + host + "]";
            }
            return request.getScheme() + "://" + host + (defaultPort ? "" : ":" + port);
        });
    }

    /** The first language of {@code Accept-Language} that the app supports, if any. */
    public static Optional<Language> preferredLanguage() {
        return current().map(request -> request.getHeader("Accept-Language")).flatMap(ClientRequest::parse);
    }

    private static Optional<Language> parse(String header) {
        if (header == null || header.isBlank()) {
            return Optional.empty();
        }
        try {
            List<Locale.LanguageRange> ranges = Locale.LanguageRange.parse(header);
            for (Locale.LanguageRange range : ranges) {
                String tag = range.getRange().toLowerCase(Locale.ROOT);
                if (tag.equals("tr") || tag.startsWith("tr-")) {
                    return Optional.of(Language.TR);
                }
                if (tag.equals("en") || tag.startsWith("en-")) {
                    return Optional.of(Language.EN);
                }
            }
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    private static Optional<HttpServletRequest> current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            return Optional.of(servlet.getRequest());
        }
        return Optional.empty();
    }
}
