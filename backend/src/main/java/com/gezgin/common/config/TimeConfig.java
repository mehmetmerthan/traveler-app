package com.gezgin.common.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The injectable clock (BR-1.8) and the app timezone (BR-1.1). */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

    /** UTC system clock. Code must use this instead of calling {@code now()} directly. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Zone for calendar days, month boundaries and day/night windows. */
    @Bean
    ZoneId appZoneId(GezginProperties properties) {
        return properties.timezone();
    }
}
