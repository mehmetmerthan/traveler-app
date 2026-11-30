package com.gezgin.media;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Selects the storage adapter by {@code gezgin.media.storage.type}: {@code local} (default, files on disk) or {@code gcs} (a Google
 * Cloud Storage or Firebase Storage bucket, docs/ops/DEPLOYMENT.md). Anything else, or {@code gcs} without a bucket, stops the
 * start-up. No network call is made at start-up.
 */
@Configuration(proxyBeanMethods = false)
class MediaStorageConfig {

    private static final Logger LOG = LoggerFactory.getLogger(MediaStorageConfig.class);

    @Bean
    MediaStorage mediaStorage(MediaProperties properties) {
        MediaProperties.Storage settings = properties.storage();
        switch (settings.type().strip().toLowerCase(Locale.ROOT)) {
            case "local":
                return new LocalDiskMediaStorage(Path.of(settings.directory()));
            case "gcs":
                MediaProperties.Gcs gcs = settings.gcs();
                if (gcs.bucket() == null || gcs.bucket().isBlank()) {
                    throw new IllegalStateException("gezgin.media.storage.type=gcs needs gezgin.media.storage.gcs.bucket "
                            + "(environment variable GEZGIN_MEDIA_STORAGE_GCS_BUCKET)");
                }
                LOG.info("Media storage: Cloud Storage bucket");
                return new GcsMediaStorage(client(gcs), gcs.bucket().strip(), gcs.prefix());
            default:
                throw new IllegalStateException("gezgin.media.storage.type must be 'local' or 'gcs'");
        }
    }

    private static Storage client(MediaProperties.Gcs gcs) {
        StorageOptions.Builder builder = StorageOptions.newBuilder();
        if (gcs.projectId() != null && !gcs.projectId().isBlank()) {
            builder.setProjectId(gcs.projectId().strip());
        }
        if (gcs.credentialsJson() != null && !gcs.credentialsJson().isBlank()) {
            try {
                builder.setCredentials(GoogleCredentials.fromStream(
                        new ByteArrayInputStream(gcs.credentialsJson().getBytes(StandardCharsets.UTF_8))));
            } catch (IOException | RuntimeException e) {
                // Never include the exception text: it can quote part of the key.
                throw new IllegalStateException("gezgin.media.storage.gcs.credentials-json is not a valid service account key");
            }
        }
        return builder.build().getService();
    }
}
