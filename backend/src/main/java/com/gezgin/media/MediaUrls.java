package com.gezgin.media;

import com.gezgin.common.web.ClientRequest;
import java.net.URI;
import java.net.URISyntaxException;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Builds the URLs of stored files. The URL of a file is {@code <origin>/api/media/files/<key>}. The origin is
 * {@code gezgin.media.public-base-url}, which is required outside the {@code dev} and {@code test} profiles: behind a
 * TLS-terminating proxy the origin seen by the server is internal, and the client would be given URLs it must send its token to.
 * In {@code dev} and {@code test} a blank value derives the origin from the request, so the same URL works from a phone,
 * an emulator or a browser.
 */
@Component
class MediaUrls {

    static final String FILES_PATH = "/api/media/files/";

    private final String configuredBase;

    MediaUrls(MediaProperties properties, Environment environment) {
        String base = properties.publicBaseUrl().strip();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        boolean development = environment.acceptsProfiles(Profiles.of("dev", "test"));
        if (base.isEmpty() && !development) {
            throw new IllegalStateException("gezgin.media.public-base-url (environment variable "
                    + "GEZGIN_MEDIA_PUBLIC_BASE_URL) must be set to the absolute public URL of this API, "
                    + "for example https://api.example.com");
        }
        if (!base.isEmpty() && !isAbsoluteHttp(base)) {
            throw new IllegalStateException("gezgin.media.public-base-url must be an absolute http or https URL");
        }
        this.configuredBase = base;
    }

    private static boolean isAbsoluteHttp(String value) {
        try {
            URI uri = new URI(value);
            return ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) && uri.getHost() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    String file(String key) {
        String base = configuredBase.isEmpty() ? ClientRequest.origin().orElse("") : configuredBase;
        return base + FILES_PATH + key;
    }
}
