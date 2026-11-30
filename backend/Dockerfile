# syntax=docker/dockerfile:1
# Production image of the Gezgin backend (docs/ops/DEPLOYMENT.md). Build context: this directory (backend/).
#   docker build -t gezgin-backend:0.1.0 backend
# Tests are not part of the image build: the backend gate (scripts/verify-backend.sh) runs them. No secret is read at build
# time or stored in a layer; every setting comes from environment variables when the container starts.

# ---- build: the boot jar with the Gradle wrapper (Gradle 9.9.3) on the JDK pinned in ARCHITECTURE section 2.1 -----------------
FROM eclipse-temurin:25.0.5_8-jdk-noble AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
# A checkout with CRLF line endings would break the wrapper script on Linux.
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
COPY src src
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew bootJar --no-daemon --console=plain \
    && cp build/libs/*.jar /workspace/gezgin-backend.jar

# ---- runtime: slim JRE 25, non-root --------------------------------------------------------------------------------------
FROM eclipse-temurin:25.0.5_8-jre-noble
RUN groupadd --system --gid 10001 gezgin \
    && useradd --system --uid 10001 --gid gezgin --home-dir /app --shell /usr/sbin/nologin gezgin \
    && mkdir -p /app /data/media \
    && chown -R gezgin:gezgin /app /data
WORKDIR /app
COPY --from=build --chown=gezgin:gezgin /workspace/gezgin-backend.jar /app/gezgin-backend.jar
COPY --chown=gezgin:gezgin --chmod=0755 docker/healthcheck.sh /usr/local/bin/healthcheck.sh

# The production profile takes every secret and endpoint from the environment and stops the start-up when one is missing.
ENV SPRING_PROFILES_ACTIVE=prod \
    GEZGIN_MEDIA_STORAGE_DIRECTORY=/data/media \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
USER gezgin
EXPOSE 8080
# Files of the local-disk media adapter. Mount a volume here, or switch to a bucket (GEZGIN_MEDIA_STORAGE_TYPE=gcs).
VOLUME ["/data/media"]
HEALTHCHECK --interval=30s --timeout=6s --start-period=90s --retries=3 CMD ["/usr/local/bin/healthcheck.sh"]
ENTRYPOINT ["java", "-jar", "/app/gezgin-backend.jar"]
