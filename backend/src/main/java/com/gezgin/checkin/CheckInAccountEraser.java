package com.gezgin.checkin;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL section 9, D-049): removes the check-ins of the user with their photo rows. The
 * photo files and media rows belong to the user too, so the media eraser (order 10) has already deleted them and queued
 * their files for removal after commit; the visit rows follow the account by cascade. The likes and comments on these
 * check-ins go with them by cascade (their counters are on the rows being deleted); the likes and comments of the user on
 * check-ins of OTHER users are erased by the feed module after the social eraser (order 26), which corrects those counters.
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
