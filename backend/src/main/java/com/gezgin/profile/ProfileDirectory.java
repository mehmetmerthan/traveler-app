package com.gezgin.profile;

import com.gezgin.profile.ProfileViews.UserView;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * The public interface of the profile module for modules that embed a user in their own types (the author of a
 * check-in, the refreshed profile in a check-in result). Visibility is decided by the policy inside
 * {@link ProfileService}; nothing here bypasses it.
 */
@Component
public class ProfileDirectory {

    private final ProfileService profiles;

    ProfileDirectory(ProfileService profiles) {
        this.profiles = profiles;
    }

    /** The user as {@code viewerId} sees them, or empty when the policy says the user does not exist for the viewer. */
    public Optional<UserView> user(UUID viewerId, UUID targetId) {
        return profiles.user(viewerId, targetId);
    }

    /** The viewer's own profile with current counters. */
    public UserView own(UUID userId) {
        return profiles.own(userId);
    }
}
