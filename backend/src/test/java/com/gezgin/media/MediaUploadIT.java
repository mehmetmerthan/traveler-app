package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.common.settings.Settings;
import com.gezgin.support.ImageFixtures;
import com.gezgin.support.MediaTestBase;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * POST /api/media (API_CONTRACT section 8, BR-17): validation, size limits, re-encoding, metadata stripping,
 * unguessable keys and the upload rate limit.
 */
class MediaUploadIT extends MediaTestBase {

    @Autowired
    MediaStorage storage;

    private byte[] stored(Rest upload, String field) {
        return storage.get(keyOf(upload.json(field))).orElseThrow();
    }

    private static BufferedImage decode(byte[] bytes) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(bytes));
    }

    @Test
    void anAuthenticatedUploadAnswers201WithTheContractShapeAndCreatesAnUnattachedObject_BR17_3() throws Exception {
        TestUser user = createSignedInUser();

        Rest response = uploadFile(user.accessToken(), "photo.jpg", "image/jpeg", ImageFixtures.jpeg(300, 200));

        assertThat(response.status()).isEqualTo(201);
        assertThat(response.header("Content-Type")).startsWith("application/json");
        assertThat(response.<Map<String, Object>>json("$")).containsOnlyKeys("id", "url", "thumbnailUrl", "width", "height");
        assertThat(response.<Integer>json("$.width")).isEqualTo(300);
        assertThat(response.<Integer>json("$.height")).isEqualTo(200);
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT owner_id, attached_to_type, attached_to_id, content_type, width, height, bytes"
                        + " FROM media_object WHERE id = ?::uuid", response.<String>json("$.id"));
        assertThat(row.get("owner_id")).isEqualTo(user.id());
        assertThat(row.get("attached_to_type")).isNull();
        assertThat(row.get("attached_to_id")).isNull();
        assertThat(row.get("content_type")).isEqualTo("image/jpeg");
        assertThat(((Number) row.get("bytes")).intValue()).isEqualTo(stored(response, "$.url").length);
    }

    @Test
    void keysAreUnguessableRandomAndDifferentForDisplayAndThumbnail_BR17_5() {
        TestUser user = createSignedInUser();
        Set<String> keys = new HashSet<>();

        for (int i = 0; i < 5; i++) {
            Rest response = uploadJpeg(user.accessToken());
            String display = keyOf(response.json("$.url"));
            String thumbnail = keyOf(response.json("$.thumbnailUrl"));
            assertThat(display).isNotEqualTo(thumbnail);
            // 32 random bytes as unpadded URL-safe Base64: 43 characters, 256 bits (at least 128 are required).
            assertThat(display).matches("[A-Za-z0-9_-]{43}");
            assertThat(thumbnail).matches("[A-Za-z0-9_-]{43}");
            keys.add(display);
            keys.add(thumbnail);
        }
        assertThat(keys).hasSize(10);
    }

    @Test
    void theDisplayVersionIsBoundedAndTheThumbnailSmallerAndNothingIsEnlarged_BR17_2() throws Exception {
        TestUser user = createSignedInUser();

        Rest big = uploadFile(user.accessToken(), "big.jpg", "image/jpeg", ImageFixtures.jpeg(3000, 2000));
        Rest small = uploadFile(user.accessToken(), "small.jpg", "image/jpeg", ImageFixtures.jpeg(200, 100));

        assertThat(big.<Integer>json("$.width")).isEqualTo(1600);
        assertThat(big.<Integer>json("$.height")).isEqualTo(1067);
        BufferedImage thumbnail = decode(stored(big, "$.thumbnailUrl"));
        assertThat(Math.max(thumbnail.getWidth(), thumbnail.getHeight())).isEqualTo(320);
        assertThat(small.<Integer>json("$.width")).isEqualTo(200);
        assertThat(small.<Integer>json("$.height")).isEqualTo(100);
        BufferedImage smallThumbnail = decode(stored(small, "$.thumbnailUrl"));
        assertThat(smallThumbnail.getWidth()).isEqualTo(200);
    }

    @Test
    void storedFilesAreJpegWhateverWasUploaded_D023() throws Exception {
        TestUser user = createSignedInUser();

        Rest png = uploadFile(user.accessToken(), "a.png", "image/png", ImageFixtures.png(120, 80));
        Rest webp = uploadFile(user.accessToken(), "a.webp", "image/webp", ImageFixtures.WEBP_LOSSLESS);

        for (Rest response : new Rest[] {png, webp}) {
            assertThat(response.status()).isEqualTo(201);
            for (String field : new String[] {"$.url", "$.thumbnailUrl"}) {
                byte[] file = stored(response, field);
                assertThat(file[0] & 0xFF).isEqualTo(0xFF);
                assertThat(file[1] & 0xFF).isEqualTo(0xD8);
            }
        }
        assertThat(png.<Integer>json("$.width")).isEqualTo(120);
    }

    @Test
    void transparencyIsFlattenedOntoAWhiteBackground_D023() throws Exception {
        TestUser user = createSignedInUser();

        Rest response = uploadFile(user.accessToken(), "t.png", "image/png", ImageFixtures.pngWithTransparency(100, 60));

        BufferedImage image = decode(stored(response, "$.url"));
        int transparentSide = image.getRGB(90, 30);
        assertThat((transparentSide >> 16) & 0xFF).isGreaterThan(240);
        assertThat((transparentSide >> 8) & 0xFF).isGreaterThan(240);
        assertThat(transparentSide & 0xFF).isGreaterThan(240);
        assertThat((image.getRGB(10, 30) >> 16) & 0xFF).isLessThan(60);
    }

    @Test
    void exifLocationAndOtherMetadataAreRemovedFromBothStoredFiles_BR17_2() {
        TestUser user = createSignedInUser();
        byte[] original = ImageFixtures.jpegWithPrivateMetadata(400, 300, 1);
        // The fixture really carries the EXIF block, its GPS tags and the comment.
        assertThat(ImageFixtures.hasApp1(original)).isTrue();
        assertThat(ImageFixtures.contains(original, "Exif")).isTrue();
        assertThat(ImageFixtures.contains(original, ImageFixtures.SECRET_COMMENT)).isTrue();

        Rest response = uploadFile(user.accessToken(), "gps.jpg", "image/jpeg", original);

        assertThat(response.status()).isEqualTo(201);
        for (String field : new String[] {"$.url", "$.thumbnailUrl"}) {
            byte[] file = stored(response, field);
            assertThat(ImageFixtures.hasApp1(file)).as("APP1 (EXIF or XMP) in %s", field).isFalse();
            assertThat(ImageFixtures.contains(file, "Exif")).as("Exif in %s", field).isFalse();
            assertThat(ImageFixtures.contains(file, "GPS")).isFalse();
            assertThat(ImageFixtures.contains(file, ImageFixtures.SECRET_COMMENT)).as("comment in %s", field).isFalse();
        }
        // The file the client downloads through the API is the sanitized one.
        Rest downloaded = download(user.accessToken(), response.json("$.url"));
        assertThat(ImageFixtures.hasApp1(downloaded.body())).isFalse();
    }

    @Test
    void exifOrientationIsAppliedToThePixels_BR17_2() throws Exception {
        TestUser user = createSignedInUser();

        // Orientation 6 means "rotate 90 degrees clockwise to display": a 200x100 file shows as 100x200.
        Rest response = uploadFile(user.accessToken(), "o.jpg", "image/jpeg",
                ImageFixtures.jpegWithPrivateMetadata(200, 100, 6));

        assertThat(response.<Integer>json("$.width")).isEqualTo(100);
        assertThat(response.<Integer>json("$.height")).isEqualTo(200);
        BufferedImage image = decode(stored(response, "$.url"));
        assertThat(image.getWidth()).isEqualTo(100);
        assertThat(image.getHeight()).isEqualTo(200);
        // The light left half of the original is now the top half.
        assertThat((image.getRGB(50, 20) >> 16) & 0xFF).isGreaterThan(200);
        assertThat((image.getRGB(50, 180) >> 16) & 0xFF).isLessThan(100);
    }

    @Test
    void theRealTypeDecidesNotTheNameOrTheDeclaredType_BR17_2() {
        TestUser user = createSignedInUser();

        // A genuine PNG with a .jpg name and a JPEG content type is a PNG and is accepted.
        Rest renamedPng = uploadFile(user.accessToken(), "photo.jpg", "image/jpeg", ImageFixtures.png(50, 50));
        assertThat(renamedPng.status()).isEqualTo(201);

        // Formats outside JPEG, PNG and WebP are refused whatever they claim to be.
        Rest gif = uploadFile(user.accessToken(), "photo.jpg", "image/jpeg", ImageFixtures.gif(50, 50));
        assertThat(gif.status()).isEqualTo(400);
        assertThat(gif.text()).isEqualTo("{\"code\":\"MEDIA_INVALID\"}");
        assertThat(uploadFile(user.accessToken(), "a.png", "image/png", "<svg xmlns=\"http://www.w3.org/2000/svg\"/>"
                .getBytes()).status()).isEqualTo(400);
        assertThat(uploadFile(user.accessToken(), "a.jpg", "image/jpeg", "<html><script>alert(1)</script></html>"
                .getBytes()).status()).isEqualTo(400);
        assertThat(uploadFile(user.accessToken(), "a.jpg", "image/jpeg", "just some text".getBytes()).status())
                .isEqualTo(400);
        assertThat(uploadFile(user.accessToken(), "a.jpg", "image/jpeg", new byte[0]).status()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_object WHERE owner_id = ?", Integer.class,
                user.id())).isEqualTo(1);
    }

    @Test
    void validMagicBytesWithUndecodableContentAreRefused_BR17_2() {
        TestUser user = createSignedInUser();
        byte[] truncated = ImageFixtures.jpeg(400, 300);
        byte[] cut = java.util.Arrays.copyOf(truncated, 30);
        byte[] garbage = new byte[2000];
        garbage[0] = (byte) 0xFF;
        garbage[1] = (byte) 0xD8;
        garbage[2] = (byte) 0xFF;
        byte[] fakePng = ImageFixtures.png(50, 50).clone();
        for (int i = 40; i < fakePng.length - 20; i++) {
            fakePng[i] = 0;
        }

        for (byte[] content : new byte[][] {cut, garbage, fakePng}) {
            Rest response = uploadFile(user.accessToken(), "x.jpg", "image/jpeg", content);
            assertThat(response.status()).isEqualTo(400);
            assertThat(response.text()).isEqualTo("{\"code\":\"MEDIA_INVALID\"}");
        }
    }

    @Test
    void anImageWithTooManyPixelsIsRefusedBeforeItIsDecoded_BR17_2() {
        TestUser user = createSignedInUser();
        long started = System.nanoTime();

        // 60000 x 60000 = 3.6 billion pixels declared in a header of a few dozen bytes.
        Rest response = uploadFile(user.accessToken(), "bomb.png", "image/png",
                ImageFixtures.pngDeclaringHugeDimensions(60_000, 60_000));

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.text()).isEqualTo("{\"code\":\"MEDIA_INVALID\"}");
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    void jpegAndWebpBombsAreRefusedBeforeDecodingLikePng_BR17_2() {
        TestUser user = createSignedInUser();

        Rest jpeg = uploadFile(user.accessToken(), "b.jpg", "image/jpeg",
                ImageFixtures.jpegDeclaringHugeDimensions(60_000, 60_000));
        Rest webp = uploadFile(user.accessToken(), "b.webp", "image/webp", ImageFixtures.webpDeclaringHugeDimensions());

        for (Rest response : new Rest[] {jpeg, webp}) {
            assertThat(response.status()).isEqualTo(400);
            assertThat(response.text()).isEqualTo("{\"code\":\"MEDIA_INVALID\"}");
        }
    }

    /** Spellings of the media path that routing decodes to /api/media but a raw string comparison does not match. */
    private static final String[] ENCODED_PATHS = {"/api/%6dedia", "/%61pi/media", "/%61%70%69/%6d%65%64%69%61"};

    @Test
    void encodedSpellingsOfTheMediaPathAreRateLimitedLikeThePlainPath_D050() {
        TestUser user = createSignedInUser();
        for (int i = 0; i < 60; i++) {
            rateLimiter.hit("media-user:" + user.id(), 60, Duration.ofHours(1));
        }
        byte[] body = multipart(new Part("file", "a.jpg", "image/jpeg", ImageFixtures.jpeg(64, 48)));

        assertThat(post(user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY, body, true).status())
                .isEqualTo(429);
        for (String path : ENCODED_PATHS) {
            Rest response = postTo(path, user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY, body, true);
            assertThat(response.status()).as(path).isEqualTo(429);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_object", Integer.class)).isZero();
    }

    @Test
    void encodedSpellingsOfTheMediaPathAreSizeLimitedAndGetTheJsonUnauthenticatedBody_API8() {
        TestUser user = createSignedInUser();
        settings.set(Settings.MEDIA_MAX_UPLOAD_BYTES, 50_000, null);
        byte[] huge = multipart(new Part("file", "a.jpg", "image/jpeg", padded(ImageFixtures.jpeg(64, 64), 200_000)));
        byte[] small = multipart(new Part("file", "a.jpg", "image/jpeg", ImageFixtures.jpeg(64, 48)));

        for (String path : ENCODED_PATHS) {
            Rest tooLarge = postTo(path, user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY, huge, true);
            assertThat(tooLarge.status()).as(path).isEqualTo(413);
            assertThat(tooLarge.<Integer>json("$.maxBytes")).isEqualTo(50_000);
            Rest anonymous = postTo(path, null, "multipart/form-data; boundary=" + BOUNDARY, small, true);
            assertThat(anonymous.status()).as(path).isEqualTo(401);
            assertThat(anonymous.text()).as(path).isEqualTo("{\"code\":\"UNAUTHENTICATED\"}");
        }
    }

    @Test
    void theRequestMustHaveExactlyOnePartNamedFile_API8() {
        TestUser user = createSignedInUser();
        byte[] image = ImageFixtures.jpeg(40, 40);

        Rest noPart = post(user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY, multipart(), true);
        Rest wrongName = post(user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY,
                multipart(new Part("image", "a.jpg", "image/jpeg", image)), true);
        Rest twoFiles = post(user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY,
                multipart(new Part("file", "a.jpg", "image/jpeg", image), new Part("file", "b.jpg", "image/jpeg", image)),
                true);
        Rest extraField = post(user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY,
                multipart(new Part("file", "a.jpg", "image/jpeg", image), new Part("note", null, null, "x".getBytes())),
                true);
        Rest notMultipart = post(user.accessToken(), "application/octet-stream", image, true);
        Rest jsonBody = post(user.accessToken(), "application/json", "{\"file\":\"x\"}".getBytes(), true);
        Rest fieldInsteadOfFile = post(user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY,
                multipart(new Part("file", null, null, image)), true);

        for (Rest response : new Rest[] {noPart, wrongName, twoFiles, extraField, notMultipart, jsonBody,
            fieldInsteadOfFile}) {
            assertThat(response.status()).isEqualTo(400);
            assertThat(response.text()).isEqualTo("{\"code\":\"MEDIA_INVALID\"}");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_object", Integer.class)).isZero();
    }

    @Test
    void aMalformedMultipartBodyIsMediaInvalidNotAServerError_API8() {
        TestUser user = createSignedInUser();

        Rest response = post(user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY,
                "this is not a multipart body at all".getBytes(), true);

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.text()).isEqualTo("{\"code\":\"MEDIA_INVALID\"}");
    }

    @Test
    void aFileOverTheConfiguredLimitIsRefusedWith413AndMaxBytes_BR17_2() {
        TestUser user = createSignedInUser();
        settings.set(Settings.MEDIA_MAX_UPLOAD_BYTES, 50_000, null);

        // Larger than the limit plus the framing allowance: refused from the Content-Length alone.
        byte[] huge = padded(ImageFixtures.jpeg(64, 64), 200_000);
        Rest early = uploadFile(user.accessToken(), "a.jpg", "image/jpeg", huge);
        // Within the framing allowance but over the limit: refused once the part is known.
        byte[] slightly = padded(ImageFixtures.jpeg(64, 64), 60_000);
        Rest late = uploadFile(user.accessToken(), "a.jpg", "image/jpeg", slightly);

        for (Rest response : new Rest[] {early, late}) {
            assertThat(response.status()).isEqualTo(413);
            assertThat(response.json("$.code").toString()).isEqualTo("MEDIA_TOO_LARGE");
            assertThat(response.<Integer>json("$.maxBytes")).isEqualTo(50_000);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_object", Integer.class)).isZero();
    }

    @Test
    void aFileAtTheLimitIsAccepted_BR17_2() {
        TestUser user = createSignedInUser();
        byte[] image = ImageFixtures.jpeg(64, 64);
        settings.set(Settings.MEDIA_MAX_UPLOAD_BYTES, image.length, null);

        Rest exactly = uploadFile(user.accessToken(), "a.jpg", "image/jpeg", image);
        settings.set(Settings.MEDIA_MAX_UPLOAD_BYTES, image.length - 1, null);
        Rest oneOver = uploadFile(user.accessToken(), "a.jpg", "image/jpeg", image);

        assertThat(exactly.status()).isEqualTo(201);
        assertThat(oneOver.status()).isEqualTo(413);
    }

    @Test
    void aChunkedBodyIsStoppedAtTheMultipartCeilingNotBufferedWithoutBound_BR17_2() {
        TestUser user = createSignedInUser();
        // The test ceiling is 1 MiB; this body of unknown length is 1.5 MiB.
        byte[] huge = padded(ImageFixtures.jpeg(64, 64), 1_500_000);

        Rest response = post(user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY,
                multipart(new Part("file", "a.jpg", "image/jpeg", huge)), false);

        assertThat(response.status()).isEqualTo(413);
        assertThat(response.json("$.code").toString()).isEqualTo("MEDIA_TOO_LARGE");
        assertThat(response.<Integer>json("$.maxBytes")).isEqualTo(1024 * 1024 - 65_536);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_object", Integer.class)).isZero();
    }

    @Test
    void aSmallChunkedUploadWorks_API8() {
        TestUser user = createSignedInUser();

        Rest response = post(user.accessToken(), "multipart/form-data; boundary=" + BOUNDARY,
                multipart(new Part("file", "a.jpg", "image/jpeg", ImageFixtures.jpeg(64, 64))), false);

        assertThat(response.status()).isEqualTo(201);
    }

    @Test
    void anAnonymousOrInvalidlyAuthenticatedUploadIs401WithAJsonBodyBeforeAnyBodyIsRead_API8() {
        byte[] body = multipart(new Part("file", "a.jpg", "image/jpeg", ImageFixtures.jpeg(64, 64)));

        for (String token : new String[] {null, "garbage"}) {
            Rest response = post(token, "multipart/form-data; boundary=" + BOUNDARY, body, true);
            assertThat(response.status()).isEqualTo(401);
            assertThat(response.header("Content-Type")).startsWith("application/json");
            assertThat(response.text()).isEqualTo("{\"code\":\"UNAUTHENTICATED\"}");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_object", Integer.class)).isZero();
    }

    @Test
    void uploadsAreRateLimitedPerUserWithRetryAfter_D050() {
        TestUser user = createSignedInUser();
        TestUser other = createSignedInUser();
        int limit = 60;
        for (int i = 0; i < limit - 1; i++) {
            rateLimiter.hit("media-user:" + user.id(), limit, Duration.ofHours(1));
        }

        Rest last = uploadJpeg(user.accessToken());
        Rest limited = uploadJpeg(user.accessToken());
        Rest otherUser = uploadJpeg(other.accessToken());

        assertThat(last.status()).isEqualTo(201);
        assertThat(limited.status()).isEqualTo(429);
        assertThat(limited.json("$.code").toString()).isEqualTo("RATE_LIMITED");
        assertThat(limited.<Number>json("$.retryAfterSeconds").longValue()).isPositive();
        assertThat(limited.header("Retry-After")).isNotNull();
        assertThat(otherUser.status()).isEqualTo(201);

        clock.advance(Duration.ofHours(1).plusSeconds(1));
        assertThat(uploadJpeg(freshToken(user)).status()).isEqualTo(201);
    }

    @Test
    void theAddressLimitIsCountedFirstAndAppliesAcrossUsers_D050() {
        TestUser user = createSignedInUser();
        for (int i = 0; i < 200; i++) {
            rateLimiter.hit("media-ip:127.0.0.1", 200, Duration.ofHours(1));
        }

        Rest limited = uploadJpeg(user.accessToken());

        assertThat(limited.status()).isEqualTo(429);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_object", Integer.class)).isZero();
    }

    /** The JPEG followed by filler bytes after its end marker, so the file is large but still decodes. */
    private static byte[] padded(byte[] jpeg, int totalSize) {
        byte[] result = java.util.Arrays.copyOf(jpeg, totalSize);
        return result;
    }
}
