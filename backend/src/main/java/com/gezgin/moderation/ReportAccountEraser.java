package com.gezgin.moderation;

import com.gezgin.identity.AccountDataEraser;
import java.util.UUID;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Account deletion (BR-16.11, DATA_MODEL section 9): the reports the user filed are deleted, and so are the reports about
 * the user's content: that content is erased with the account, so nothing is left for an administrator to act on, and a
 * report's note is text another person wrote about the user. It deletes only rows of its own table by key and takes no lock
 * of the lock order, so its position among the erasers (the moderation order 40, next to the feedback eraser) is free.
 */
@Component
@Order(40)
class ReportAccountEraser implements AccountDataEraser {

    private final ReportRepository repository;

    ReportAccountEraser(ReportRepository repository) {
        this.repository = repository;
    }

    @Override
    public void erase(UUID userId) {
        repository.eraseOf(userId);
    }
}
