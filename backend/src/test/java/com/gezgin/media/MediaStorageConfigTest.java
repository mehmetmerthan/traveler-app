package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which storage adapter the configuration selects, and that a bad choice stops the start-up. */
class MediaStorageConfigTest {

    @TempDir
    Path directory;

    private final MediaStorageConfig config = new MediaStorageConfig();

    private static MediaProperties with(MediaProperties.Storage storage) {
        return new MediaProperties(storage, null, null, null, "");
    }

    @Test
    void localDiskIsTheDefault() {
        MediaStorage storage = config.mediaStorage(with(MediaProperties.Storage.local(directory.toString())));

        assertThat(storage).isInstanceOf(LocalDiskMediaStorage.class);
    }

    @Test
    void gcsNeedsABucket() {
        MediaProperties.Storage storage = new MediaProperties.Storage("gcs", "unused", new MediaProperties.Gcs(" ", "", "", ""));

        assertThatThrownBy(() -> config.mediaStorage(with(storage)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("GEZGIN_MEDIA_STORAGE_GCS_BUCKET");
    }

    @Test
    void gcsWithABucketAndNoCredentialsBuildsWithoutANetworkCall() {
        MediaProperties.Storage storage = new MediaProperties.Storage("gcs", "unused",
                new MediaProperties.Gcs("my-bucket", "media/", "my-project", ""));

        assertThat(config.mediaStorage(with(storage))).isInstanceOf(GcsMediaStorage.class);
    }

    @Test
    void anInvalidServiceAccountKeyStopsTheStartWithoutQuotingIt() {
        MediaProperties.Storage storage = new MediaProperties.Storage("gcs", "unused",
                new MediaProperties.Gcs("my-bucket", "", "", "not-json-top-secret"));

        assertThatThrownBy(() -> config.mediaStorage(with(storage)))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining("top-secret");
    }

    @Test
    void anUnknownTypeStopsTheStart() {
        MediaProperties.Storage storage = new MediaProperties.Storage("s3", "unused", new MediaProperties.Gcs("", "", "", ""));

        assertThatThrownBy(() -> config.mediaStorage(with(storage))).isInstanceOf(IllegalStateException.class);
    }
}
