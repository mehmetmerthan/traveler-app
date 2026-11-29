package com.gezgin.checkin;

import com.gezgin.checkin.CheckInRepository.CheckInRow;
import com.gezgin.checkin.CheckInViews.CheckInView;
import com.gezgin.media.MediaService;
import com.gezgin.media.PhotoView;
import com.gezgin.place.PlaceDirectory;
import com.gezgin.place.PlaceViews.PlaceView;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds the {@code CheckIn} views of rows the caller already decided the viewer may see ({@link CheckInAccess}): the
 * photos are read without a visibility check of their own (D-054), so no row may reach this class unchecked. The
 * places, authors and photos of a page are loaded together, not per row. A row whose author or place cannot be
 * resolved is left out (when in doubt, hide).
 */
@Component
class CheckInViewAssembler {

    private final CheckInRepository repository;
    private final PlaceDirectory places;
    private final ProfileDirectory profiles;
    private final MediaService media;

    CheckInViewAssembler(CheckInRepository repository, PlaceDirectory places, ProfileDirectory profiles,
            MediaService media) {
        this.repository = repository;
        this.places = places;
        this.profiles = profiles;
        this.media = media;
    }

    /** The views of the rows in the same order; rows that cannot be resolved are absent. */
    List<CheckInView> assemble(UUID viewerId, List<CheckInRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<UUID> placeIds = new LinkedHashSet<>();
        Set<UUID> authorIds = new LinkedHashSet<>();
        List<UUID> checkInIds = new ArrayList<>();
        for (CheckInRow row : rows) {
            placeIds.add(row.placeId());
            authorIds.add(row.userId());
            checkInIds.add(row.id());
        }
        Map<UUID, PlaceView> placeViews = places.views(viewerId, placeIds);
        Map<UUID, UserView> authors = new HashMap<>();
        for (UUID authorId : authorIds) {
            profiles.user(viewerId, authorId).ifPresent(user -> authors.put(authorId, user));
        }
        Map<UUID, List<UUID>> photoIds = repository.photoMediaIds(checkInIds);
        Set<UUID> allPhotoIds = new LinkedHashSet<>();
        photoIds.values().forEach(allPhotoIds::addAll);
        Map<UUID, PhotoView> photos = allPhotoIds.isEmpty() ? Map.of() : media.photos(allPhotoIds);

        List<CheckInView> views = new ArrayList<>(rows.size());
        for (CheckInRow row : rows) {
            PlaceView place = placeViews.get(row.placeId());
            UserView author = authors.get(row.userId());
            if (place == null || author == null) {
                continue;
            }
            List<PhotoView> rowPhotos = new ArrayList<>();
            for (UUID mediaId : photoIds.getOrDefault(row.id(), List.of())) {
                PhotoView photo = photos.get(mediaId);
                if (photo != null) {
                    rowPhotos.add(photo);
                }
            }
            boolean own = row.userId().equals(viewerId);
            views.add(new CheckInView(row.id(), author, place, row.caption(), rowPhotos, row.createdAt(),
                    row.editedAt(), own, own, row.likeCount(), row.commentCount(), false));
        }
        return views;
    }

    /** The view of one row, or empty when it cannot be resolved. */
    Optional<CheckInView> assembleOne(UUID viewerId, CheckInRow row) {
        return assemble(viewerId, List.of(row)).stream().findFirst();
    }
}
