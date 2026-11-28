package com.gezgin.identity;

import com.gezgin.common.i18n.Language;
import com.gezgin.common.mail.MailDispatcher;
import com.gezgin.common.mail.MailMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends the emails of the identity module after the transaction that issued the code has committed,
 * so a rolled-back registration never mails a code and a mail failure never undoes data (BR-16.6).
 */
@Component
class IdentityMailer {

    /** A code was issued; the event carries the plain code only in memory until the mail is sent. */
    record CodeIssued(String email, CodePurpose purpose, String code, Language language, int ttlMinutes) {
        @Override
        public String toString() {
            return "CodeIssued[purpose=" + purpose + "]";
        }
    }

    private final MailDispatcher dispatcher;

    IdentityMailer(MailDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onCodeIssued(CodeIssued event) {
        dispatcher.dispatch(message(event));
    }

    static MailMessage message(CodeIssued event) {
        boolean turkish = event.language() == Language.TR;
        return switch (event.purpose()) {
            case EMAIL_VERIFY -> turkish
                    ? new MailMessage(event.email(), "Gezgin e-posta doğrulama kodunuz",
                            "Merhaba,\n\nGezgin e-posta doğrulama kodunuz: " + event.code() + "\n\n"
                            + "Bu kod " + event.ttlMinutes() + " dakika boyunca geçerlidir. "
                            + "Bu işlemi siz başlatmadıysanız bu e-postayı yok sayabilirsiniz.\n")
                    : new MailMessage(event.email(), "Your Gezgin email verification code",
                            "Hello,\n\nYour Gezgin email verification code is: " + event.code() + "\n\n"
                            + "The code is valid for " + event.ttlMinutes() + " minutes. "
                            + "If you did not start this, you can ignore this email.\n");
            case PASSWORD_RESET -> turkish
                    ? new MailMessage(event.email(), "Gezgin şifre sıfırlama kodunuz",
                            "Merhaba,\n\nGezgin şifre sıfırlama kodunuz: " + event.code() + "\n\n"
                            + "Bu kod " + event.ttlMinutes() + " dakika boyunca geçerlidir. "
                            + "Şifre sıfırlamayı siz istemediyseniz bu e-postayı yok sayabilirsiniz; "
                            + "şifreniz değişmez.\n")
                    : new MailMessage(event.email(), "Your Gezgin password reset code",
                            "Hello,\n\nYour Gezgin password reset code is: " + event.code() + "\n\n"
                            + "The code is valid for " + event.ttlMinutes() + " minutes. "
                            + "If you did not ask for a reset, you can ignore this email; "
                            + "your password stays the same.\n");
        };
    }
}
