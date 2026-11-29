package com.gezgin.media;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.media.MediaRepository.Keys;
import com.gezgin.media.MediaRepository.MediaRow;
import com.gezgin.social.Visibility;
import com.gezgin.social.VisibilityPolicy;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Stored images: upload, attachment, download authorization, cleanup (BR-17). Other modules use the public
 * methods ({@link #attach}, {@link #discard}, {@link #photos}); the REST controller uses the rest.
 *
 * <p>Files are written before the row and deleted after the transaction that removes the row has committed, so a
 * row never points at a missing file and a rollback never loses a file that is still referenced.
 */
@Service
public class MediaService {

    private static final Logger LOG = LoggerFactory.getLogger(MediaService.class);
    private static final int CLEANUP_BATCH = 200;
    private static final SecureRandom RANDOM = new SecureRandom();

    /** A stored file ready to be sent. */
    record Download(byte[] content) {}

    private final MediaRepository repository;
    private final MediaStorage storage;
    private final ImageProcessor images;
    private final MediaUrls urls;
    private final VisibilityPolicy visibility;
    private final MediaProperties properties;
    private final Clock clock;

    MediaService(MediaRepository repository, MediaStorage storage, ImageProcessor images, MediaUrls urls,
            VisibilityPolicy visibility, MediaProperties properties, Clock clock) {
        this.repository = repository;
        this.storage = storage;
        this.images = images;
        this.urls = urls;
        this.visibility = visibility;
        this.properties = properties;
        this.clock = clock;
    }

    /** A random key of 256 bits as 43 URL-safe characters. */
    static String newKey() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // ---- upload ---------------------------------------------------------------------------

    /**
     * Validates, re-encodes and stores an uploaded image for {@code ownerId}; the new media object is unattached
     * (BR-17.3).
     *
     * @throws GezginException {@code MEDIA_INVALID} for anything that is not a decodable JPEG, PNG or WebP
     */
    PhotoView upload(UUID ownerId, byte[] original) {
        ImageProcessor.Processed processed = images.process(original);
        String storageKey = newKey();
        String thumbKey = newKey();
        UUID id = UUID.randomUUID();
        storage.put(storageKey, processed.display());
        try {
            storage.put(thumbKey, processed.thumbnail());
            repository.insert(id, ownerId, storageKey, thumbKey, processed.width(), processed.height(),
                    processed.display().length, clock.instant());
        } catch (RuntimeException e) {
            deleteQuietly(storageKey);
            deleteQuietly(thumbKey);
            throw e;
        }
        return new PhotoView(id, urls.file(storageKey), urls.file(thumbKey), processed.width(), processed.height());
    }

    // ---- public API for other modules -----------------------------------------------------

    /**
     * Attaches an unattached upload of {@code ownerId} to its target (BR-17.3).
     *
     * @throws GezginException {@code MEDIA_INVALID} when the media does not exist, belongs to someone else or is
     *     already attached
     */
    @Transactional
    public void attach(UUID ownerId, UUID mediaId, AttachmentType type, UUID targetId) {
        if (!repository.attach(mediaId, ownerId, type, targetId)) {
            throw new GezginException(ErrorCode.MEDIA_INVALID, "Media is unknown, not owned or already attached");
        }
    }

    /**
     * Removes a media object and, once the surrounding transaction commits, its files. Used when an avatar is
     * replaced or cleared, so the old image stops being downloadable at once.
     */
    @Transactional
    public void discard(UUID mediaId) {
        repository.delete(mediaId).ifPresent(keys -> deleteFilesAfterCommit(List.of(keys)));
    }

    /**
     * The ids among {@code ids} that are uploads of {@code ownerId} and still unattached: what a check-in may use as new
     * photos (BR-3.3). Unknown, foreign and attached ids are absent.
     */
    @Transactional(readOnly = true)
    public Set<UUID> unattachedUploadsOf(UUID ownerId, Collection<UUID> ids) {
        Set<UUID> usable = new HashSet<>();
        for (MediaRow row : repository.findAll(ids)) {
            if (row.ownerId().equals(ownerId) && !row.attached()) {
                usable.add(row.id());
            }
        }
        return usable;
    }

    /** The photos for the given media ids; unknown ids are absent from the result. */
    @Transactional(readOnly = true)
    public Map<UUID, PhotoView> photos(Collection<UUID> ids) {
        Map<UUID, PhotoView> photos = new HashMap<>();
        for (MediaRow row : repository.findAll(ids)) {
            photos.put(row.id(), photo(row));
        }
        return photos;
    }

    /** Deletes every media object of a user (account deletion); the files go after commit (BR-16.11). */
    @Transactional
    public void eraseOwnedBy(UUID ownerId) {
        deleteFilesAfterCommit(repository.deleteAllOwnedBy(ownerId));
    }

    private PhotoView photo(MediaRow row) {
        return new PhotoView(row.id(), urls.file(row.storageKey()), urls.file(row.thumbKey()), row.width(), row.height());
    }

    // ---- download -------------------------------------------------------------------------

    /**
     * The stored file for {@code key} when {@code viewerId} may see it. The decision is re-evaluated on every
     * request (ARCHITECTURE section 6, BR-17.5):
     * <ul>
     *   <li>an unattached upload is the uploader's alone (so it can be previewed before it is attached);
     *   <li>an avatar or cover belongs to the basic profile (BR-12.7), visible whenever the owner is; the avatar also
     *       to the user who blocked the owner (the blocked list shows it), the cover not;
     *   <li>a check-in photo is content: visible only when the visibility policy shows the owner's content (to the owner
     *       too, which the policy answers as SELF).
     * </ul>
     * A file the viewer may not see is indistinguishable from an unknown key.
     */
    @Transactional(readOnly = true)
    Optional<Download> download(UUID viewerId, String key) {
        Optional<MediaRow> found = repository.findByKey(key);
        if (found.isEmpty() || !mayView(viewerId, found.get())) {
            return Optional.empty();
        }
        return storage.get(key).map(Download::new);
    }

    private boolean mayView(UUID viewerId, MediaRow row) {
        if (!row.attached()) {
            // Ownership, not visibility: only the uploader sees an upload that nothing uses yet (BR-17.3).
            return row.ownerId().equals(viewerId);
        }
        return switch (row.attachedToType()) {
            case AVATAR -> visibility.maySeeAvatar(viewerId, row.ownerId());
            case COVER -> visibility.of(viewerId, row.ownerId()).isPresent();
            case CHECKIN -> visibility.of(viewerId, row.ownerId()).map(Visibility::canSeeContent).orElse(false);
        };
    }

    // ---- cleanup --------------------------------------------------------------------------

    /**
     * Deletes unattached uploads older than {@code gezgin.media.cleanup.unattached-ttl} (24 hours, BR-17.3),
     * rows and files. Idempotent; each batch is one atomic statement, so a concurrent attach and the cleanup can
     * never both win.
     *
     * @return the number of objects removed
     */
    public int cleanupUnattached() {
        Instant cutoff = clock.instant().minus(properties.cleanup().unattachedTtl());
        int removed = 0;
        List<Keys> batch;
        do {
            batch = repository.deleteUnattachedBefore(cutoff, CLEANUP_BATCH);
            batch.forEach(this::deleteFiles);
            removed += batch.size();
        } while (batch.size() == CLEANUP_BATCH);
        if (removed > 0) {
            LOG.info("Removed {} unattached media objects", removed);
        }
        return removed;
    }

    // ---- files ----------------------------------------------------------------------------

    private void deleteFilesAfterCommit(List<Keys> keys) {
        if (keys.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    keys.forEach(MediaService.this::deleteFiles);
                }
            });
        } else {
            keys.forEach(this::deleteFiles);
        }
    }

    private void deleteFiles(Keys keys) {
        deleteQuietly(keys.storageKey());
        deleteQuietly(keys.thumbKey());
    }

    private void deleteQuietly(String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException e) {
            // The row is gone and the key unguessable, so a leftover file is unreachable; do not fail the caller.
            LOG.warn("Could not delete a media file: {}", e.getClass().getSimpleName());
        }
    }
}
