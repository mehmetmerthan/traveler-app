package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.media.ImageProcessor.Format;
import com.gezgin.support.ImageFixtures;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Unit tests of the image pipeline (BR-17.2, D-023) without HTTP. */
class ImageProcessorTest {

    private static ImageProcessor processor(long maxPixels) {
        return new ImageProcessor(new MediaProperties(
                MediaProperties.Storage.local("unused"),
                new MediaProperties.Image(800, 100, 0.8, 0.7, maxPixels, 2, Duration.ofMillis(50)),
                new MediaProperties.Upload(0, 1, 1),
                new MediaProperties.Cleanup(Duration.ofHours(24), Duration.ofHours(1)),
                ""));
    }

    private static ErrorCode codeOf(Runnable action) {
        return ((GezginException) catchThrowable(action)).code();
    }

    private static Throwable catchThrowable(Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            return t;
        }
        throw new AssertionError("Expected a failure");
    }

    @Test
    void theRealTypeComesFromTheLeadingBytes_BR17_2() {
        assertThat(ImageProcessor.detect(ImageFixtures.jpeg(10, 10))).contains(Format.JPEG);
        assertThat(ImageProcessor.detect(ImageFixtures.png(10, 10))).contains(Format.PNG);
        assertThat(ImageProcessor.detect(ImageFixtures.WEBP_LOSSLESS)).contains(Format.WEBP);
        assertThat(ImageProcessor.detect(ImageFixtures.gif(10, 10))).isEmpty();
        assertThat(ImageProcessor.detect("GIF89a".getBytes())).isEmpty();
        assertThat(ImageProcessor.detect("BM".getBytes())).isEmpty();
        assertThat(ImageProcessor.detect(new byte[0])).isEmpty();
        // A RIFF container that is not WebP (for example WAV) is not accepted.
        assertThat(ImageProcessor.detect("RIFF\0\0\0\0WAVEfmt ".getBytes())).isEmpty();
    }

    @Test
    void anImageOverThePixelLimitIsRefusedBeforeDecodingAndOneAtTheLimitPasses_BR17_2() {
        byte[] image = ImageFixtures.png(100, 100);

        assertThat(processor(10_000).process(image).width()).isEqualTo(100);
        assertThat(codeOf(() -> processor(9_999).process(image))).isEqualTo(ErrorCode.MEDIA_INVALID);
    }

    @Test
    void jpegAndWebpHeadersDeclaringTooManyPixelsAreRefusedBeforeDecoding_BR17_2() {
        ImageProcessor processor = processor(16_000_000);

        for (byte[] bomb : new byte[][] {ImageFixtures.jpegDeclaringHugeDimensions(30_000, 30_000),
            ImageFixtures.webpDeclaringHugeDimensions()}) {
            assertThat(codeOf(() -> processor.process(bomb))).isEqualTo(ErrorCode.MEDIA_INVALID);
        }
    }

    @Test
    void whenAllSlotsAreBusyTheAnswerIsRateLimitedNotAnOutOfMemoryError_BR17_2() throws Exception {
        ImageProcessor processor = processor(16_000_000);
        processor.slots().acquire(2);
        try {
            assertThatThrownBy(() -> processor.process(ImageFixtures.jpeg(20, 20)))
                    .isInstanceOfSatisfying(GezginException.class, e -> {
                        assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED);
                        assertThat(((Number) e.details().get("retryAfterSeconds")).longValue()).isPositive();
                    });
        } finally {
            processor.slots().release(2);
        }
        assertThat(processor.process(ImageFixtures.jpeg(20, 20)).width()).isEqualTo(20);
    }

    @Test
    void aFailedDecodeReleasesItsSlot_BR17_2() {
        ImageProcessor processor = processor(16_000_000);

        for (int i = 0; i < 5; i++) {
            assertThat(codeOf(() -> processor.process(ImageFixtures.jpegDeclaringHugeDimensions(30_000, 30_000))))
                    .isEqualTo(ErrorCode.MEDIA_INVALID);
        }
        assertThat(processor.slots().availablePermits()).isEqualTo(2);
    }

    @Test
    void aHugeDeclaredImageIsRefusedWithoutAllocatingItsPixels_BR17_2() {
        byte[] bomb = ImageFixtures.pngDeclaringHugeDimensions(100_000, 100_000);

        assertThat(codeOf(() -> processor(25_000_000).process(bomb))).isEqualTo(ErrorCode.MEDIA_INVALID);
    }

    @Test
    void theDisplayEdgeAndTheThumbnailEdgeComeFromConfiguration_D023() {
        ImageProcessor.Processed processed = processor(25_000_000).process(ImageFixtures.jpeg(2000, 1000));

        assertThat(processed.width()).isEqualTo(800);
        assertThat(processed.height()).isEqualTo(400);
        assertThat(processed.thumbnail()).isNotEmpty();
        assertThat(processed.thumbnail().length).isLessThan(processed.display().length);
    }

    @Test
    void garbageThatLooksLikeAnImageIsMediaInvalidNeverAnUnexpectedException_BR17_2() {
        byte[] jpegHeaderOnly = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0};
        byte[] pngHeaderOnly = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        byte[] riffOnly = "RIFF\0\0\0\0WEBPVP8 ".getBytes();

        for (byte[] content : new byte[][] {jpegHeaderOnly, pngHeaderOnly, riffOnly}) {
            assertThatThrownBy(() -> processor(25_000_000).process(content))
                    .isInstanceOfSatisfying(GezginException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.MEDIA_INVALID));
        }
    }
}
