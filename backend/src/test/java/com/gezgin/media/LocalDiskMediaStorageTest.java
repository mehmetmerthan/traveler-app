package com.gezgin.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The local-disk adapter of the {@link MediaStorage} port (BR-17.4). */
class LocalDiskMediaStorageTest {

    @TempDir
    Path root;

    @Test
    void storesReadsAndDeletesAFile_BR17_4() {
        MediaStorage storage = new LocalDiskMediaStorage(root);
        String key = MediaService.newKey();

        storage.put(key, new byte[] {1, 2, 3});

        assertThat(storage.get(key)).contains(new byte[] {1, 2, 3});
        storage.delete(key);
        assertThat(storage.get(key)).isEmpty();
        storage.delete(key);
    }

    @Test
    void anUnknownKeyIsEmptyNotAnError_BR17_4() {
        assertThat(new LocalDiskMediaStorage(root).get(MediaService.newKey())).isEmpty();
    }

    @Test
    void keysThatCouldEscapeTheDirectoryAreRefused_BR17_4() {
        MediaStorage storage = new LocalDiskMediaStorage(root);

        for (String key : new String[] {"../../etc/passwd", "..", "a/b", "a\\b", "", "short", "x".repeat(200),
            "with space123456789012345", "%2e%2e%2f1234567890123456"}) {
            assertThat(storage.get(key)).as(key).isEmpty();
            storage.delete(key);
            assertThatThrownBy(() -> storage.put(key, new byte[1])).as(key).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void aWriteLeavesNoTemporaryFileBehind_BR17_4() throws IOException {
        MediaStorage storage = new LocalDiskMediaStorage(root);

        storage.put(MediaService.newKey(), new byte[100]);
        storage.put(MediaService.newKey(), new byte[100]);

        try (Stream<Path> files = Files.walk(root)) {
            assertThat(files.filter(Files::isRegularFile).filter(p -> p.getFileName().toString().endsWith(".part")))
                    .isEmpty();
        }
    }

    @Test
    void generatedKeysAreRandomUrlSafeAnd256Bits_BR17_5() {
        String first = MediaService.newKey();
        String second = MediaService.newKey();

        assertThat(first).matches("[A-Za-z0-9_-]{43}").isNotEqualTo(second);
    }
}
