package com.gezgin.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The Expo receipts follow-up (D-071): tickets are remembered, polled after the delay, and gone devices lose their token. */
class PushReceiptIT extends NotificationTestBase {

    private static final String TOKEN_2 = "ExponentPushToken[second-device-0123456789]";

    @Autowired
    private PushReceiptService receipts;

    @BeforeEach
    void emptyReceipts() {
        jdbc.update("DELETE FROM push_receipt");
        pushes.receiptIdOf = token -> "ticket-" + token.substring(token.length() - 8);
    }

    private int pending() {
        return count("SELECT count(*) FROM push_receipt");
    }

    private void pushTo(TestUser owner) {
        follow(createSignedInUser(), owner);
    }

    @Test
    void aTicketIsRemembered_andNothingIsAskedBeforeTheDelay() {
        TestUser owner = createSignedInUser();
        register(owner, TOKEN);
        pushTo(owner);
        assertThat(pending()).isEqualTo(1);

        clock.advance(Duration.ofMinutes(14));
        assertThat(receipts.poll()).isZero();

        assertThat(pushes.receiptRequests).isEmpty();
        assertThat(pending()).isEqualTo(1);
    }

    @Test
    void aDeviceNotRegisteredReceiptRemovesTheTokenAndTheTicket() {
        TestUser owner = createSignedInUser();
        register(owner, TOKEN);
        register(owner, TOKEN_2);
        pushTo(owner);
        assertThat(pending()).isEqualTo(2);
        pushes.receiptStatuses.put("ticket-" + TOKEN.substring(TOKEN.length() - 8), PushOutcome.Status.DEVICE_NOT_REGISTERED);
        pushes.receiptStatuses.put("ticket-" + TOKEN_2.substring(TOKEN_2.length() - 8), PushOutcome.Status.SENT);

        clock.advance(Duration.ofMinutes(16));
        assertThat(receipts.poll()).isEqualTo(1);

        assertThat(jdbc.queryForList("SELECT token FROM push_token WHERE user_id = ?", String.class, owner.id()))
                .containsExactly(TOKEN_2);
        assertThat(pending()).isZero();
        assertThat(pushes.receiptRequests).hasSize(1);
        assertThat(pushes.receiptRequests.get(0)).hasSize(2);
    }

    @Test
    void aReceiptNotReadyYetIsAskedAgain_andDroppedAfterTheMaximumAge() {
        TestUser owner = createSignedInUser();
        register(owner, TOKEN);
        pushTo(owner);

        clock.advance(Duration.ofMinutes(16));
        receipts.poll();
        assertThat(pending()).isEqualTo(1);
        clock.advance(Duration.ofMinutes(10));
        receipts.poll();
        assertThat(pending()).isEqualTo(1);
        assertThat(pushes.receiptRequests).hasSize(2);

        clock.advance(Duration.ofHours(24));
        receipts.poll();
        assertThat(pending()).isZero();
        assertThat(pushes.receiptRequests).hasSize(2);
        assertThat(count("SELECT count(*) FROM push_token WHERE token = ?", TOKEN)).isEqualTo(1);
    }

    @Test
    void aTicketWhoseTokenIsGoneIsDroppedWithoutAskingTheService() {
        TestUser owner = createSignedInUser();
        register(owner, TOKEN);
        pushTo(owner);
        jdbc.update("DELETE FROM push_token WHERE token = ?", TOKEN);

        clock.advance(Duration.ofMinutes(16));
        receipts.poll();

        assertThat(pending()).isZero();
        assertThat(pushes.receiptRequests).isEmpty();
    }

    @Test
    void anAdapterWithoutReceiptIdsLeavesNothingPending() {
        pushes.receiptIdOf = token -> null;
        TestUser owner = createSignedInUser();
        register(owner, TOKEN);
        pushTo(owner);

        assertThat(pushes.sent).hasSize(1);
        assertThat(pending()).isZero();
        assertThat(receipts.poll()).isZero();
    }

    @Test
    void aTokenReportedGoneAtSendTimeLeavesNoTicket() {
        pushes.statusOf = token -> PushOutcome.Status.DEVICE_NOT_REGISTERED;
        TestUser owner = createSignedInUser();
        register(owner, TOKEN);
        pushTo(owner);

        assertThat(pending()).isZero();
    }
}
