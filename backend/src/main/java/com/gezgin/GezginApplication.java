package com.gezgin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point of the Gezgin backend, a modular monolith (ARCHITECTURE §3). */
@SpringBootApplication
@ConfigurationPropertiesScan
public class GezginApplication {

    public static void main(String[] args) {
        SpringApplication.run(GezginApplication.class, args);
    }
}
