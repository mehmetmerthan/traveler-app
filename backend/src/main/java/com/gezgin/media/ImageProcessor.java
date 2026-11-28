package com.gezgin.media;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.error.RateLimitedException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Component;

/**
 * Validates and re-encodes an uploaded image (BR-17.2, D-023).
 *
 * <ol>
 *   <li>The real type is detected from the leading bytes; only JPEG, PNG and WebP pass. The declared content
 *       type and file name are never consulted.
 *   <li>The pixel dimensions are read from the header and checked against {@code gezgin.media.image.max-pixels}
 *       before anything is decoded, so a small file cannot expand into an enormous bitmap.
 *   <li>The image is decoded (the TwelveMonkeys plugins add robust JPEG and WebP readers), the EXIF orientation of
 *       a JPEG is applied, transparency is flattened onto white, and the display version is scaled down to a
 *       bounded long edge (never enlarged).
 *   <li>Display version and thumbnail are written as new JPEG files. Nothing is copied from the original, so no
 *       metadata (EXIF, GPS, XMP, ICC, comments) survives: removal is guaranteed by construction.
 * </ol>
 */
@Component
class ImageProcessor {

    /** The accepted formats with the name ImageIO calls their readers. */
    enum Format {
        JPEG("jpeg"),
        PNG("png"),
        WEBP("webp");

        private final String readerName;

        Format(String readerName) {
            this.readerName = readerName;
        }
    }

    /**
     * The two stored files of one upload.
     *
     * @param display the display version (JPEG)
     * @param width width of the display version
     * @param height height of the display version
     * @param thumbnail the thumbnail (JPEG)
     */
    record Processed(byte[] display, int width, int height, byte[] thumbnail) {}

    private final MediaProperties.Image settings;
    private final Semaphore slots;

    ImageProcessor(MediaProperties properties) {
        this.settings = properties.image();
        this.slots = new Semaphore(settings.maxConcurrent(), true);
    }

    /**
     * @throws GezginException {@code MEDIA_INVALID} when the bytes are not a decodable JPEG, PNG or WebP, or the
     *     image is larger than the pixel limit
     */
    Processed process(byte[] original) {
        Format format = detect(original).orElseThrow(ImageProcessor::invalid);
        acquireSlot();
        try {
            return decodeAndEncode(original, format);
        } finally {
            slots.release();
        }
    }

    /** The slots that bound concurrent decoding (heap protection); tests hold one to simulate load. */
    Semaphore slots() {
        return slots;
    }

    private void acquireSlot() {
        try {
            if (!slots.tryAcquire(settings.acquireTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
                throw new RateLimitedException(Math.max(1, settings.acquireTimeout().toSeconds() + 1));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RateLimitedException(1);
        }
    }

    private Processed decodeAndEncode(byte[] original, Format format) {
        try {
            int[] size = readSize(original, format);
            long pixels = (long) size[0] * size[1];
            if (size[0] <= 0 || size[1] <= 0 || pixels > settings.maxPixels()) {
                throw invalid();
            }
            BufferedImage display = decodeAndScale(original, format, Math.max(size[0], size[1]));
            BufferedImage thumbnail = shrink(display, settings.thumbnailMaxEdge());
            return new Processed(encode(display, settings.displayQuality()), display.getWidth(), display.getHeight(),
                    encode(thumbnail, settings.thumbnailQuality()));
        } catch (IOException | RuntimeException e) {
            if (e instanceof GezginException gezgin) {
                throw gezgin;
            }
            throw invalid();
        }
    }

    /** The real type from the leading bytes (magic numbers), or empty for anything else. */
    static java.util.Optional<Format> detect(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return java.util.Optional.of(Format.JPEG);
        }
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        if (startsWith(bytes, png, 0)) {
            return java.util.Optional.of(Format.PNG);
        }
        // WebP: "RIFF", four size bytes, "WEBP".
        if (bytes.length >= 12 && startsWith(bytes, new byte[] {'R', 'I', 'F', 'F'}, 0)
                && startsWith(bytes, new byte[] {'W', 'E', 'B', 'P'}, 8)) {
            return java.util.Optional.of(Format.WEBP);
        }
        return java.util.Optional.empty();
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix, int offset) {
        if (bytes.length < offset + prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[offset + i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** Width and height from the header only; no pixel is decoded. */
    private static int[] readSize(byte[] bytes, Format format) throws IOException {
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            ImageReader reader = readerFor(input, format);
            try {
                reader.setInput(input, true, true);
                return new int[] {reader.getWidth(0), reader.getHeight(0)};
            } finally {
                reader.dispose();
            }
        }
    }

    private static ImageReader readerFor(ImageInputStream input, Format format) throws IOException {
        Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
        while (readers.hasNext()) {
            ImageReader reader = readers.next();
            String name = reader.getFormatName() == null ? "" : reader.getFormatName().toLowerCase(Locale.ROOT);
            if (name.equals(format.readerName) || (format == Format.JPEG && name.equals("jpg"))) {
                return reader;
            }
            reader.dispose();
        }
        throw invalid();
    }

    private BufferedImage decodeAndScale(byte[] bytes, Format format, int longEdge) throws IOException {
        int target = settings.displayMaxEdge();
        if (format == Format.JPEG) {
            // Thumbnailator reads the EXIF orientation of the stream and rotates the pixels accordingly.
            var builder = Thumbnails.of(new ByteArrayInputStream(bytes));
            var sized = longEdge > target ? builder.size(target, target) : builder.scale(1.0);
            return sized.imageType(BufferedImage.TYPE_INT_RGB).asBufferedImage();
        }
        BufferedImage flat = flatten(read(bytes, format));
        return shrink(flat, target);
    }

    private static BufferedImage read(byte[] bytes, Format format) throws IOException {
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            ImageReader reader = readerFor(input, format);
            try {
                reader.setInput(input, true, true);
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    /** Draws the image onto an opaque white background (D-023: transparency is flattened). */
    private static BufferedImage flatten(BufferedImage source) {
        BufferedImage flat = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = flat.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, flat.getWidth(), flat.getHeight());
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return flat;
    }

    /** The image scaled to fit {@code maxEdge} on its long side; an image that already fits is returned as is. */
    private static BufferedImage shrink(BufferedImage image, int maxEdge) throws IOException {
        if (Math.max(image.getWidth(), image.getHeight()) <= maxEdge) {
            return image;
        }
        return Thumbnails.of(image).size(maxEdge, maxEdge).imageType(BufferedImage.TYPE_INT_RGB).asBufferedImage();
    }

    /** A new JPEG from the pixels alone, with the default (JFIF only) metadata. */
    private static byte[] encode(BufferedImage image, double quality) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IllegalStateException("No JPEG writer available");
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parameters.setCompressionQuality((float) quality);
            writer.setOutput(output);
            writer.write(null, new IIOImage(image, null, null), parameters);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    private static GezginException invalid() {
        return new GezginException(ErrorCode.MEDIA_INVALID, "Not a valid JPEG, PNG or WebP image");
    }
}
