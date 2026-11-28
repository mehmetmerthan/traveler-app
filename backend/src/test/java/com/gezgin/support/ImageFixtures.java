package com.gezgin.support;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;

/** Builds the images the media tests upload. Everything is generated in memory; no binary fixture files. */
public final class ImageFixtures {

    /** A recognizable text stored in the COM segment of {@link #jpegWithPrivateMetadata}. */
    public static final String SECRET_COMMENT = "secret-comment-for-the-test";

    /** The smallest valid lossless WebP (1x1 pixel). */
    public static final byte[] WEBP_LOSSLESS =
            Base64.getDecoder().decode("UklGRhoAAABXRUJQVlA4TA0AAAAvAAAAEAcQERGIiP4HAA==");

    private ImageFixtures() {}

    /** A solid colored image with a lighter left half, so a rotation is visible in the pixels. */
    public static BufferedImage image(int width, int height, int type) {
        BufferedImage image = new BufferedImage(width, height, type);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(new Color(30, 120, 200));
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(new Color(240, 200, 40));
            graphics.fillRect(0, 0, width / 2, height);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    public static byte[] jpeg(int width, int height) {
        return write(image(width, height, BufferedImage.TYPE_INT_RGB), "jpeg");
    }

    public static byte[] png(int width, int height) {
        return write(image(width, height, BufferedImage.TYPE_INT_RGB), "png");
    }

    /** A PNG whose right half is fully transparent. */
    public static byte[] pngWithTransparency(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(new Color(10, 10, 10, 255));
            graphics.fillRect(0, 0, width / 2, height);
        } finally {
            graphics.dispose();
        }
        return write(image, "png");
    }

    /** A GIF: a real image format the service must refuse. */
    public static byte[] gif(int width, int height) {
        return write(image(width, height, BufferedImage.TYPE_INT_RGB), "gif");
    }

    /**
     * A JPEG that carries what must never reach storage: an EXIF block with an orientation and a GPS position, and a
     * comment. The orientation is the EXIF value 1 to 8.
     */
    public static byte[] jpegWithPrivateMetadata(int width, int height, int orientation) {
        byte[] plain = jpeg(width, height);
        byte[] exif = exifSegment(orientation);
        byte[] comment = commentSegment(SECRET_COMMENT);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(plain, 0, 2); // SOI
        out.writeBytes(exif);
        out.writeBytes(comment);
        out.write(plain, 2, plain.length - 2);
        return out.toByteArray();
    }

    /** Whether the bytes contain the text (the Latin-1 view of the bytes). */
    public static boolean contains(byte[] bytes, String text) {
        return new String(bytes, StandardCharsets.ISO_8859_1).contains(text);
    }

    /** Whether the JPEG has an APP1 segment (EXIF or XMP) before its image data. */
    public static boolean hasApp1(byte[] jpeg) {
        int i = 2;
        while (i + 4 <= jpeg.length && (jpeg[i] & 0xFF) == 0xFF) {
            int marker = jpeg[i + 1] & 0xFF;
            if (marker == 0xE1) {
                return true;
            }
            if (marker == 0xDA) {
                return false;
            }
            i += 2 + (((jpeg[i + 2] & 0xFF) << 8) | (jpeg[i + 3] & 0xFF));
        }
        return false;
    }

    private static byte[] commentSegment(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0xFF);
        out.write(0xFE);
        out.write((bytes.length + 2) >> 8);
        out.write((bytes.length + 2) & 0xFF);
        out.writeBytes(bytes);
        return out.toByteArray();
    }

    /** APP1 "Exif" with IFD0 (orientation, GPS pointer) and a GPS IFD (latitude and longitude), big endian. */
    private static byte[] exifSegment(int orientation) {
        ByteArrayOutputStream tiff = new ByteArrayOutputStream();
        tiff.writeBytes(new byte[] {'M', 'M', 0, 42, 0, 0, 0, 8});
        // IFD0 at offset 8: two entries.
        putShort(tiff, 2);
        entry(tiff, 0x0112, 3, 1, orientation << 16);
        entry(tiff, 0x8825, 4, 1, 38);
        putInt(tiff, 0);
        // GPS IFD at offset 38: four entries, then the rational values at 38 + 2 + 4 * 12 + 4 = 92.
        putShort(tiff, 4);
        entry(tiff, 0x0001, 2, 2, 'N' << 24);
        entry(tiff, 0x0002, 5, 3, 92);
        entry(tiff, 0x0003, 2, 2, 'E' << 24);
        entry(tiff, 0x0004, 5, 3, 116);
        putInt(tiff, 0);
        // Latitude 41 deg 0 min 30 sec and longitude 28 deg 58 min 0 sec as rationals.
        for (int value : new int[] {41, 1, 0, 1, 30, 1, 28, 1, 58, 1, 0, 1}) {
            putInt(tiff, value);
        }
        byte[] payload = tiff.toByteArray();
        ByteArrayOutputStream segment = new ByteArrayOutputStream();
        segment.write(0xFF);
        segment.write(0xE1);
        int length = 2 + 6 + payload.length;
        segment.write(length >> 8);
        segment.write(length & 0xFF);
        segment.writeBytes(new byte[] {'E', 'x', 'i', 'f', 0, 0});
        segment.writeBytes(payload);
        return segment.toByteArray();
    }

    private static void entry(ByteArrayOutputStream out, int tag, int type, int count, int value) {
        putShort(out, tag);
        putShort(out, type);
        putInt(out, count);
        putInt(out, value);
    }

    private static void putShort(ByteArrayOutputStream out, int value) {
        out.write(value >> 8);
        out.write(value);
    }

    private static void putInt(ByteArrayOutputStream out, int value) {
        out.write(value >> 24);
        out.write(value >> 16);
        out.write(value >> 8);
        out.write(value);
    }

    /** A PNG header that declares huge dimensions and carries no pixel data: the pixel limit must refuse it. */
    public static byte[] pngDeclaringHugeDimensions(int width, int height) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
        ByteArrayOutputStream ihdr = new ByteArrayOutputStream();
        putInt(ihdr, width);
        putInt(ihdr, height);
        ihdr.writeBytes(new byte[] {8, 0, 0, 0, 0}); // 8 bit grayscale, deflate, no filter, no interlace
        chunk(out, "IHDR", ihdr.toByteArray());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(ByteArrayOutputStream out, String type, byte[] data) {
        putInt(out, data.length);
        byte[] name = type.getBytes(StandardCharsets.US_ASCII);
        out.writeBytes(name);
        out.writeBytes(data);
        CRC32 crc = new CRC32();
        crc.update(name);
        crc.update(data);
        putInt(out, (int) crc.getValue());
    }

    /** A real JPEG whose SOF header is patched to declare huge dimensions (the pixel data stays small). */
    public static byte[] jpegDeclaringHugeDimensions(int width, int height) {
        byte[] jpeg = jpeg(16, 16).clone();
        for (int i = 2; i + 9 < jpeg.length; i++) {
            if ((jpeg[i] & 0xFF) == 0xFF && ((jpeg[i + 1] & 0xFF) == 0xC0 || (jpeg[i + 1] & 0xFF) == 0xC2)) {
                jpeg[i + 5] = (byte) (height >> 8);
                jpeg[i + 6] = (byte) height;
                jpeg[i + 7] = (byte) (width >> 8);
                jpeg[i + 8] = (byte) width;
                return jpeg;
            }
        }
        throw new IllegalStateException("No SOF marker found");
    }

    /** The lossless WebP fixture with its VP8L header patched to declare 16384 x 16384 pixels. */
    public static byte[] webpDeclaringHugeDimensions() {
        byte[] webp = WEBP_LOSSLESS.clone();
        // Offset 20 is the VP8L signature byte 0x2f; then 14 bits width-1 and 14 bits height-1, little endian.
        webp[21] = (byte) 0xFF;
        webp[22] = (byte) 0xFF;
        webp[23] = (byte) 0xFF;
        webp[24] = 0x0F;
        return webp;
    }

    private static byte[] write(BufferedImage image, String format) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(image, format, out)) {
                throw new IllegalStateException("No writer for " + format);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
