plugins {
    java
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.gezgin"
version = "0.1.0"

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

repositories {
    mavenCentral()
}

springBoot {
    // Exposes the server version to the application (appInfo.serverVersion) without a build timestamp,
    // so the generated file is reproducible.
    buildInfo {
        properties {
            time = null
        }
    }
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-graphql")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    // Access tokens are HS256 JWTs verified with Spring Security's JOSE support (D-024).
    implementation("org.springframework.security:spring-security-oauth2-jose")
    // Argon2id password hashing: Spring Security's Argon2PasswordEncoder needs BouncyCastle (D-024).
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.flywaydb:flyway-database-postgresql")
    // Image processing (D-023): resizing and EXIF orientation, robust JPEG and WebP decoding.
    implementation("net.coobird:thumbnailator:0.4.21")
    implementation("com.twelvemonkeys.imageio:imageio-jpeg:3.15.3")
    implementation("com.twelvemonkeys.imageio:imageio-webp:3.15.3")
    // Production media storage in a Google Cloud Storage or Firebase Storage bucket (D-005, D-006; no AWS). Used only when
    // gezgin.media.storage.type=gcs (docs/ops/DEPLOYMENT.md).
    implementation("com.google.cloud:google-cloud-storage:2.76.0")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all", "-Xlint:-processing", "-Xlint:-serial"))
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStandardStreams = false
    }
}

