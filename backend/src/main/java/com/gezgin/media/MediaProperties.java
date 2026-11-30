package com.gezgin.media;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Static media configuration (prefix {@code gezgin.media}). The tunable BR-2 number
 * {@code media.maxUploadBytes} is a runtime setting and is not repeated here.
 *
 * @param storage where files are kept (local disk, or a Cloud Storage bucket)
 * @param image image processing parameters
 * @param upload upload guard parameters
 * @param cleanup unattached-media cleanup (BR-17.3)
 * @param publicBaseUrl absolute base URL put in front of media paths, for example {@code https://api.example.com};
 *     blank derives the origin from the request that asks for the URL
 */
@Validated
@ConfigurationProperties("gezgin.media")
public record MediaProperties(
        @Valid @DefaultValue Storage storage,
        @Valid @DefaultValue Image image,
        @Valid @DefaultValue Upload upload,
        @Valid @DefaultValue Cleanup cleanup,
        @DefaultValue("") String publicBaseUrl) {

    /**
     * @param type {@code local} (default) or {@code gcs} (a Google Cloud Storage or Firebase Storage bucket)
     * @param gcs settings of the bucket adapter, used only when the type is {@code gcs}
     * @param directory root directory of the local-disk adapter; relative paths resolve against the working
     *     directory ({@code .local-data/media} in development, a temporary directory in tests)
     */
    public record Storage(
            @NotBlank @DefaultValue("local") String type,
            @NotBlank @DefaultValue(".local-data/media") String directory,
            @Valid @DefaultValue Gcs gcs) {

        /** The local-disk settings with the given directory (tests). */
        public static Storage local(String directory) {
            return new Storage("local", directory, new Gcs("", "", "", ""));
        }
    }

    /**
     * Settings of the bucket adapter (type {@code gcs}).
     *
     * @param bucket the bucket name (required); a Firebase Storage bucket is a Cloud Storage bucket
     * @param prefix optional folder prefix inside the bucket, for example {@code media/}; blank for the bucket root
     * @param projectId optional Google Cloud project id; blank takes it from the credentials
     * @param credentialsJson optional content of a service account key (JSON). A secret: only in the environment, never
     *     printed. Blank uses the application default credentials (a workload identity, or the file named by
     *     GOOGLE_APPLICATION_CREDENTIALS)
     */
    public record Gcs(
            @DefaultValue("") String bucket,
            @DefaultValue("") String prefix,
            @DefaultValue("") String projectId,
            @DefaultValue("") String credentialsJson) {

        @Override
        public String toString() {
            return "Gcs[bucket=" + bucket + ", prefix=" + prefix + ", projectId=" + projectId + ", credentialsJson="
                    + (credentialsJson == null || credentialsJson.isBlank() ? "" : "***") + "]";
        }
    }

    /**
     * @param displayMaxEdge longest edge of the display version in pixels (never enlarged)
     * @param thumbnailMaxEdge longest edge of the thumbnail in pixels
     * @param displayQuality JPEG quality of the display version, 0.1 to 1.0
     * @param thumbnailQuality JPEG quality of the thumbnail, 0.1 to 1.0
     * @param maxConcurrent images processed at the same time; a decode can need about 4 bytes per pixel of heap
     * @param acquireTimeout how long a request waits for a free slot before it is answered with RATE_LIMITED
     * @param maxPixels largest accepted decoded image (width times height, default 16 million: a 12 megapixel phone photo
     *     fits, the client resizes before upload anyway, BR-17.1); larger images are refused
     *     before they are decoded, so a small file cannot expand into gigabytes of memory
     */
    public record Image(
            @Min(64) @DefaultValue("1600") int displayMaxEdge,
            @Min(16) @DefaultValue("320") int thumbnailMaxEdge,
            @DecimalMin("0.1") @DecimalMax("1.0") @DefaultValue("0.85") double displayQuality,
            @DecimalMin("0.1") @DecimalMax("1.0") @DefaultValue("0.8") double thumbnailQuality,
            @Min(1) @DefaultValue("16000000") long maxPixels,
            @Min(1) @DefaultValue("2") int maxConcurrent,
            @DefaultValue("PT1S") Duration acquireTimeout) {}

    /**
     * @param requestOverheadBytes allowance for multipart framing on top of {@code media.maxUploadBytes}
     * @param perUserPerHour uploads one user may start per hour
     * @param perAddressPerHour uploads one client address may start per hour (counted first)
     */
    public record Upload(
            @Min(0) @DefaultValue("65536") long requestOverheadBytes,
            @Min(1) @DefaultValue("60") int perUserPerHour,
            @Min(1) @DefaultValue("200") int perAddressPerHour) {}

    /**
     * @param unattachedTtl age after which an unattached upload is deleted (BR-17.3: 24 hours)
     * @param interval pause between two scheduled runs; a run also happens at startup (catch-up)
     */
    public record Cleanup(
            @DefaultValue("PT24H") Duration unattachedTtl,
            @DefaultValue("PT1H") Duration interval) {}
}
