package com.gezgin.media;

import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

/**
 * The effective size limits of an upload. {@code media.maxUploadBytes} (BR-2, editable at runtime) is the limit of
 * the image file; the multipart parser has a fixed ceiling for the whole request body
 * ({@code spring.servlet.multipart.max-request-size}) that also stops chunked bodies of unknown length, so the
 * effective file limit is the smaller of the two. A request body may exceed the file limit only by the multipart framing
 * allowance {@code gezgin.media.upload.request-overhead-bytes}.
 */
@Component
class MediaUploadLimits {

    private final RuntimeSettings settings;
    private final long overheadBytes;
    private final long ceilingBytes;

    MediaUploadLimits(RuntimeSettings settings, MediaProperties properties,
            @Value("${spring.servlet.multipart.max-request-size:6MB}") DataSize ceiling) {
        this.settings = settings;
        this.overheadBytes = properties.upload().requestOverheadBytes();
        this.ceilingBytes = ceiling.toBytes();
    }

    /** The largest accepted image file, reported to clients as {@code maxBytes}. */
    long maxFileBytes() {
        return Math.max(0, Math.min(settings.get(Settings.MEDIA_MAX_UPLOAD_BYTES), ceilingBytes - overheadBytes));
    }

    /** The largest accepted request body: the file limit plus the multipart framing allowance. */
    long maxBodyBytes() {
        return maxFileBytes() + overheadBytes;
    }
}
