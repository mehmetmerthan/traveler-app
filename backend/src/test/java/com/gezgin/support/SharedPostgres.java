package com.gezgin.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One PostgreSQL container for the whole test run, started on first use and removed by
 * Testcontainers' resource reaper when the JVM exits. Flyway applies all migrations from scratch.
 * The image is the same one the Compose stack uses (ARCHITECTURE section 2.3).
 */
public final class SharedPostgres {

    private static final PostgreSQLContainer CONTAINER = new PostgreSQLContainer("postgres:18.7-trixie");

    static {
        CONTAINER.start();
    }

    private SharedPostgres() {}

    /** Points the Spring datasource at the shared container. */
    public static void register(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", CONTAINER::getJdbcUrl);
        registry.add("spring.datasource.username", CONTAINER::getUsername);
        registry.add("spring.datasource.password", CONTAINER::getPassword);
    }
}
