package com.gezgin.checkin;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL section 9, D-049): removes the check-ins of the user with their photo rows. The
 * photo files and media rows belong to the user too, so the media eraser (order 10) has already deleted them and queued
 * their files for removal after commit; the visit rows follow the account by cascade. No counter on another user or on a
 * place exists yet that a check-in feeds (likes and comments arrive with Phase 4, which corrects them when it adds them).
 */
@Component
@Order(15)
class CheckInAccountEraser implements AccountDataEraser {

    private final CheckInRepository repository;

    CheckInAccountEraser(CheckInRepository repository) {
        this.repository = repository;
    }

    @Override
    public void erase(UUID userId) {
        repository.deleteAllOf(userId);
    }
}
