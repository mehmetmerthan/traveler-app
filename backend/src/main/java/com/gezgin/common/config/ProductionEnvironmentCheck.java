package com.gezgin.common.config;

import java.util.List;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Runs {@link ProductionGuard#problems} as soon as the configuration is loaded, before any bean is created, so a deployment that forgot
 * several variables sees all of them in one message instead of the first bean that happens to fail. Only the {@code prod} profile is
 * checked. Registered in {@code META-INF/spring.factories}.
 */
public class ProductionEnvironmentCheck implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        check(event.getEnvironment());
    }

    static void check(Environment environment) {
        if (!environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }
        List<String> problems = ProductionGuard.problems(environment);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The production configuration is incomplete or unsafe (docs/ops/DEPLOYMENT.md):\n - "
                    + String.join("\n - ", problems));
        }
    }
}
