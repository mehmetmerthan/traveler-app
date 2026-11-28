package com.gezgin.common.system;

import com.gezgin.common.config.GezginProperties;
import com.gezgin.common.graphql.PublicOperation;
import java.time.Clock;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/** System operations: {@code ping} and {@code appInfo}. Both are public (API_CONTRACT section 3). */
@Controller
class SystemController {

    private static final String UNKNOWN_VERSION = "unknown";

    private final GezginProperties properties;
    private final Clock clock;
    private final String serverVersion;

    SystemController(GezginProperties properties, Clock clock, ObjectProvider<BuildProperties> buildProperties) {
        this.properties = properties;
        this.clock = clock;
        BuildProperties build = buildProperties.getIfAvailable();
        this.serverVersion = build == null ? UNKNOWN_VERSION : build.getVersion();
    }

    @PublicOperation
    @QueryMapping
    String ping() {
        return "pong";
    }

    @PublicOperation
    @QueryMapping
    AppInfo appInfo() {
        return new AppInfo(
                serverVersion,
                properties.minimumAppVersion(),
                List.copyOf(properties.supportedLanguages()),
                properties.defaultLanguage(),
                clock.instant());
    }
}
