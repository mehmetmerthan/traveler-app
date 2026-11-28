package com.gezgin.media;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11): removes every media object of the user, rows now and files after the deletion commits.
 * Runs before the profile eraser so no row of the profile still points at a media object when it goes.
 */
@Component
@Order(10)
class MediaAccountEraser implements AccountDataEraser {

    private final MediaService media;

    MediaAccountEraser(MediaService media) {
        this.media = media;
    }

    @Override
    public void erase(UUID userId) {
        media.eraseOwnedBy(userId);
    }
}
