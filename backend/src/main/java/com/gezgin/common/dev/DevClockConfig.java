package com.gezgin.common.dev;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** The one {@link Clock} bean of the {@code dev} profile (the other profiles get the system clock of {@code TimeConfig}). */
@Configuration(proxyBeanMethods = false)
@Profile("dev")
class DevClockConfig {

    @Bean
    DevClock clock() {
        return new DevClock(Clock.systemUTC());
    }
}
