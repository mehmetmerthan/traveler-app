package com.gezgin.profile;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11): removes the social links of the user. The profile row itself goes with the account
 * (cascade); its media is removed by the media module's eraser.
 */
@Component
@Order(20)
class ProfileAccountEraser implements AccountDataEraser {

    private final ProfileService profiles;

    ProfileAccountEraser(ProfileService profiles) {
        this.profiles = profiles;
    }

    @Override
    public void erase(UUID userId) {
        profiles.eraseLinks(userId);
    }
}
