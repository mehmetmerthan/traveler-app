package com.gezgin.media;

import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * {@link MediaStorage} in a Google Cloud Storage bucket (a Firebase Storage bucket is one too). Objects are private: nothing here
 * makes one public or signs a URL, so every download goes through the backend, which checks who may see the file (D-054). The
 * object name is the optional prefix plus the random key chosen by the media module, so it cannot be guessed and a key that is
 * not URL-safe never reaches the bucket. Deletion is called by the media module after the database commit, as for local disk.
 */
final class GcsMediaStorage implements MediaStorage {

    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]{16,128}");
    private static final int NOT_FOUND = 404;

    private final Storage storage;
    private final String bucket;
    private final String prefix;

    /** @param prefix a folder prefix such as {@code media/} (a trailing slash is added), or blank */
    GcsMediaStorage(Storage storage, String bucket, String prefix) {
        this.storage = storage;
        this.bucket = bucket;
        String trimmed = prefix == null ? "" : prefix.strip();
        while (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        this.prefix = trimmed.isEmpty() || trimmed.endsWith("/") ? trimmed : trimmed + "/";
    }

    @Override
    public void put(String key, byte[] content) {
        BlobId id = blob(key);
        try {
            storage.create(BlobInfo.newBuilder(id).build(), content);
        } catch (StorageException e) {
            // The message of a storage error can name the bucket and the object: keep it out of the exception we raise.
            throw new IllegalStateException("Cannot store a media file (storage error " + e.getCode() + ")");
        }
    }

    @Override
    public Optional<byte[]> get(String key) {
        if (!KEY.matcher(key).matches()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(storage.readAllBytes(blob(key)));
        } catch (StorageException e) {
            if (e.getCode() == NOT_FOUND) {
                return Optional.empty();
            }
            throw new IllegalStateException("Cannot read a media file (storage error " + e.getCode() + ")");
        }
    }

    @Override
    public void delete(String key) {
        if (!KEY.matcher(key).matches()) {
            return;
        }
        try {
            storage.delete(blob(key));
        } catch (StorageException e) {
            if (e.getCode() != NOT_FOUND) {
                throw new IllegalStateException("Cannot delete a media file (storage error " + e.getCode() + ")");
            }
        }
    }

    private BlobId blob(String key) {
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid media key");
        }
        return BlobId.of(bucket, prefix + key);
    }
}
