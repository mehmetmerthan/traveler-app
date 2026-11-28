package com.gezgin.media;

import java.util.Optional;

/**
 * Where media files live (BR-17.4, ARCHITECTURE section 7). The local-disk adapter serves development
 * and tests; a non-AWS cloud bucket adapter is added once the owner supplies credentials (HUMAN_TODO).
 *
 * <p>A key is an opaque random value chosen by the media module. Implementations must reject keys that are
 * not made of URL-safe characters, so a key can never address anything outside the store.
 */
public interface MediaStorage {

    /** Stores the bytes under the key, replacing any previous file. */
    void put(String key, byte[] content);

    /** The stored bytes, or empty when the key is unknown. */
    Optional<byte[]> get(String key);

    /** Removes the file; a missing file is not an error. */
    void delete(String key);
}
