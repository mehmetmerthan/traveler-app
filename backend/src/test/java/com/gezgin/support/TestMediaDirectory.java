package com.gezgin.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import org.springframework.test.context.DynamicPropertyRegistry;

/** One temporary media directory for the whole test run, removed when the JVM exits (never the dev directory). */
public final class TestMediaDirectory {

    private static final Path ROOT = create();

    private TestMediaDirectory() {}

    private static Path create() {
        try {
            Path root = Files.createTempDirectory("gezgin-test-media");
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try (Stream<Path> files = Files.walk(root)) {
                    files.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
                } catch (IOException e) {
                    // Best effort: a leftover temporary directory is harmless.
                }
            }));
            return root;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Points the local media storage at the temporary directory. */
    public static void register(DynamicPropertyRegistry registry) {
        registry.add("gezgin.media.storage.directory", ROOT::toString);
    }

    public static Path root() {
        return ROOT;
    }
}
