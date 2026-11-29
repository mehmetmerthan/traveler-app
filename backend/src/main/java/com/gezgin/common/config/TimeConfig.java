package com.gezgin.common.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** The injectable clock (BR-1.8) and the app timezone (BR-1.1). */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

    /**
     * UTC system clock. Code must use this instead of calling {@code now()} directly. The {@code dev} profile has its own clock with an
     * adjustable offset instead ({@code DevClockConfig}).
     */
    @Bean
    @Profile("!dev")
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Zone for calendar days, month boundaries and day/night windows. */
    @Bean
    ZoneId appZoneId(GezginProperties properties) {
        return properties.timezone();
    }
}
