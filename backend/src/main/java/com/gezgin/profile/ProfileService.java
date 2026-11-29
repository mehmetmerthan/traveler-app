package com.gezgin.profile;

import com.gezgin.common.error.ErrorCode;
import com.gezgin.common.error.GezginException;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.UnauthenticatedException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.identity.AccountDirectory;
import com.gezgin.media.AttachmentType;
import com.gezgin.media.MediaService;
import com.gezgin.media.PhotoView;
import com.gezgin.profile.ProfileInputs.SetHometownInput;
import com.gezgin.profile.ProfileInputs.SetLanguageInput;
import com.gezgin.profile.ProfileInputs.SetProfilePrivacyInput;
import com.gezgin.profile.ProfileInputs.SetSocialLinksInput;
import com.gezgin.profile.ProfileInputs.SocialLinkInput;
import com.gezgin.profile.ProfileInputs.UpdateProfileInput;
import com.gezgin.profile.ProfileRepository.CurrentMedia;
import com.gezgin.profile.ProfileRepository.ProfileRow;
import com.gezgin.profile.ProfileViews.ProfilePayload;
import com.gezgin.profile.ProfileViews.ProvinceView;
import com.gezgin.profile.ProfileViews.SocialLinkView;
import com.gezgin.profile.ProfileViews.UserView;
import com.gezgin.social.SocialGraph;
import com.gezgin.social.Visibility;
import com.gezgin.social.VisibilityPolicy;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Profile reads and edits (PRF-1, PRF-5, PRF-6, PRV-1, BR-8, BR-16.2). What a viewer may see of another user is
 * decided only by the {@link VisibilityPolicy}: every read starts with its answer, and a user it does not show is
 * "not found".
 */
@Service
class ProfileService {

    private final ProfileRepository repository;
    private final VisibilityPolicy visibility;
    private final AccountDirectory accounts;
    private final MediaService media;
    private final SocialGraph social;
    private final TransactionOperations transaction;
    private final Clock clock;

    ProfileService(ProfileRepository repository, VisibilityPolicy visibility, AccountDirectory accounts,
            MediaService media, SocialGraph social, TransactionOperations transaction, Clock clock) {
        this.repository = repository;
        this.visibility = visibility;
        this.accounts = accounts;
        this.media = media;
        this.social = social;
        this.transaction = transaction;
        this.clock = clock;
    }

    // ---- reads ----------------------------------------------------------------------------

    /** The user as {@code viewerId} sees them, or empty when the policy says the user does not exist for the viewer. */
    @Transactional(readOnly = true)
    Optional<UserView> user(UUID viewerId, UUID targetId) {
        return visibility.of(viewerId, targetId).flatMap(decision ->
                repository.find(targetId).map(row -> view(row, decision)));
    }

    /**
     * Many users as {@code viewerId} sees them: the three statements of the policy plus one for the profiles and one for
     * the photos, however many users there are. A user who does not exist for the viewer is absent from the map.
     */
    @Transactional(readOnly = true)
    Map<UUID, UserView> users(UUID viewerId, Collection<UUID> targetIds) {
        Map<UUID, Visibility> decisions = visibility.ofAll(viewerId, targetIds);
        Map<UUID, UserView> views = new HashMap<>();
        List<ProfileRow> rows = repository.findAll(decisions.keySet());
        List<UUID> mediaIds = new ArrayList<>();
        for (ProfileRow row : rows) {
            if (row.avatarMediaId() != null) {
                mediaIds.add(row.avatarMediaId());
            }
            if (row.coverMediaId() != null) {
                mediaIds.add(row.coverMediaId());
            }
        }
        Map<UUID, PhotoView> photos = mediaIds.isEmpty() ? Map.of() : media.photos(mediaIds);
        for (ProfileRow row : rows) {
            views.put(row.id(), view(row, decisions.get(row.id()), photos));
        }
        return views;
    }

    /** The viewer's own profile. */
    @Transactional(readOnly = true)
    UserView own(UUID userId) {
        return user(userId, userId).orElseThrow(UnauthenticatedException::new);
    }

    @Transactional(readOnly = true)
    Optional<UUID> idOfUsername(String username) {
        String normalized = username.strip().toLowerCase(Locale.ROOT);
        return normalized.length() > 64 ? Optional.empty() : repository.findIdByUsername(normalized);
    }

    @Transactional(readOnly = true)
    List<ProvinceView> provinces() {
        return repository.provinces();
    }

    /** Social links are content (BR-12.7): empty whenever the policy hides a user's content from the viewer. One read for all. */
    @Transactional(readOnly = true)
    Map<UserView, List<SocialLinkView>> socialLinks(List<UserView> users) {
        List<UUID> visible = users.stream().filter(user -> user.visibility().canSeeContent())
                .map(user -> user.visibility().targetId()).distinct().toList();
        Map<UUID, List<SocialLinkView>> links = visible.isEmpty() ? Map.of() : repository.links(visible);
        Map<UserView, List<SocialLinkView>> result = new HashMap<>();
        for (UserView user : users) {
            result.put(user, user.visibility().canSeeContent()
                    ? links.getOrDefault(user.visibility().targetId(), List.of()) : List.of());
        }
        return result;
    }

    private UserView view(ProfileRow row, Visibility decision) {
        List<UUID> mediaIds = new ArrayList<>();
        if (row.avatarMediaId() != null) {
            mediaIds.add(row.avatarMediaId());
        }
        if (row.coverMediaId() != null) {
            mediaIds.add(row.coverMediaId());
        }
        return view(row, decision, mediaIds.isEmpty() ? Map.of() : media.photos(mediaIds));
    }

    private UserView view(ProfileRow row, Visibility decision, Map<UUID, PhotoView> photos) {
        PhotoView avatar = row.avatarMediaId() == null ? null : photos.get(row.avatarMediaId());
        PhotoView cover = row.coverMediaId() == null ? null : photos.get(row.coverMediaId());
        String bio = row.bio() == null || row.bio().isEmpty() ? null : row.bio();
        return new UserView(row.id(), row.username(), row.firstName(), row.lastName(), bio, avatar, cover,
                row.isPrivate(), row.hometown(), row.followersCount(), row.followingCount(), row.uniquePlacesCount(),
                row.checkInsCount(), row.earnedBadgesCount(), (int) Math.min(Integer.MAX_VALUE, row.totalPoints()),
                decision);
    }

    private ProfilePayload payload(UUID userId) {
        return new ProfilePayload(own(userId), accounts.require(userId));
    }

    // ---- edits ----------------------------------------------------------------------------

    /**
     * PRF-5. Names, username, bio, avatar and cover in one transaction: when any part fails (a taken username, a
     * media id that is not the caller's) nothing changes. The profile row is locked first, so two edits of one
     * account never interleave.
     */
    @Transactional
    ProfilePayload updateProfile(UUID userId, UpdateProfileInput raw) {
        UpdateProfileInput input = raw.normalized();
        input.validate();
        CurrentMedia current = repository.lockMedia(userId).orElseThrow(UnauthenticatedException::new);
        var now = clock.instant();
        if (input.firstName() != null || input.lastName() != null) {
            repository.setNames(userId, input.firstName(), input.lastName(), now);
        }
        if (input.username() != null) {
            accounts.changeUsername(userId, input.username());
        }
        if (input.bio() != null) {
            repository.setBio(userId, input.bio().isEmpty() ? null : input.bio(), now);
        }
        if (Boolean.TRUE.equals(input.clearAvatar())) {
            repository.setAvatar(userId, null, now);
            discard(current.avatarMediaId());
        } else if (input.avatarMediaId() != null) {
            UUID mediaId = mediaId(input.avatarMediaId());
            if (!Objects.equals(mediaId, current.avatarMediaId())) {
                media.attach(userId, mediaId, AttachmentType.AVATAR, userId);
                repository.setAvatar(userId, mediaId, now);
                discard(current.avatarMediaId());
            }
        }
        if (Boolean.TRUE.equals(input.clearCover())) {
            repository.setCover(userId, null, now);
            discard(current.coverMediaId());
        } else if (input.coverMediaId() != null) {
            UUID mediaId = mediaId(input.coverMediaId());
            if (!Objects.equals(mediaId, current.coverMediaId())) {
                media.attach(userId, mediaId, AttachmentType.COVER, userId);
                repository.setCover(userId, mediaId, now);
                discard(current.coverMediaId());
            }
        }
        return payload(userId);
    }

    /**
     * PRV-1 and BR-12.6. The social module takes its locks first (a follow of this account waits for the switch, so it
     * cannot act on the old flag), the flag is stored, and a switch to public accepts every pending follow request in the
     * same transaction. Going private leaves the followers as they are.
     */
    ProfilePayload setPrivacy(UUID userId, SetProfilePrivacyInput input) {
        for (int attempt = 1; ; attempt++) {
            try {
                return transaction.execute(status -> changePrivacy(userId, input));
            } catch (SocialGraph.PrivacyLockRetry retry) {
                // Requests appeared while the switch was locking; the next attempt takes the exclusive branch.
                if (attempt == 3) {
                    throw retry;
                }
            }
        }
    }

    private ProfilePayload changePrivacy(UUID userId, SetProfilePrivacyInput input) {
        boolean becomesPrivate = Boolean.TRUE.equals(input.isPrivate());
        social.lockForPrivacyChange(userId, becomesPrivate);
        repository.setPrivate(userId, becomesPrivate, clock.instant());
        if (!becomesPrivate) {
            social.acceptPendingRequests(userId);
        }
        return payload(userId);
    }

    /** BR-8: a valid code replaces the hometown, null clears it, an unknown code is {@code VALIDATION_FAILED}. */
    @Transactional
    ProfilePayload setHometown(UUID userId, SetHometownInput input) {
        String code = input.validCodeOrNull();
        if (code != null && !repository.provinceExists(code)) {
            throw new ValidationFailedException("provinceCode", "Unknown");
        }
        repository.setHometown(userId, code, clock.instant());
        return payload(userId);
    }

    /** PRF-6: replaces the whole set of social links. */
    @Transactional
    ProfilePayload setSocialLinks(UUID userId, SetSocialLinksInput input) {
        List<SocialLinkInput> links = input.validated();
        repository.lockMedia(userId).orElseThrow(UnauthenticatedException::new);
        repository.deleteLinks(userId);
        links.forEach(link -> repository.insertLink(userId, link.platform(), link.url()));
        return payload(userId);
    }

    /** SET-1: the language of the account, which also drives the language of emails. */
    @Transactional
    ProfilePayload setLanguage(UUID userId, SetLanguageInput input) {
        if (input.language() == null) {
            throw new ValidationFailedException("language", "NotNull");
        }
        repository.setLanguage(userId, input.language(), clock.instant());
        return payload(userId);
    }

    /** Deletes the social links of the user (account deletion). */
    void eraseLinks(UUID userId) {
        repository.deleteLinks(userId);
    }

    private void discard(UUID mediaId) {
        if (mediaId != null) {
            media.discard(mediaId);
        }
    }

    private static UUID mediaId(String text) {
        try {
            return UUID.fromString(text.strip());
        } catch (IllegalArgumentException e) {
            throw new GezginException(ErrorCode.MEDIA_INVALID, "Media is unknown");
        }
    }

    /** Looks a user up for a profile query, or fails with {@code NOT_FOUND}. */
    UserView require(UUID viewerId, UUID targetId) {
        return user(viewerId, targetId).orElseThrow(() -> new NotFoundException("No such user"));
    }
}
