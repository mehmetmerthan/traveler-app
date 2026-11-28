package com.gezgin.identity;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.gezgin.support.GraphQlResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

/**
 * TECH-4, ARCHITECTURE section 6: no password, code, refresh token or access token appears in any
 * log line (captured at DEBUG) or in any GraphQL response other than the tokens of an AuthPayload.
 */
class SecretsNotLeakedIT extends IdentityTestBase {

    private static final String SECOND_PASSWORD = "Second-Secret-77";
    private static final String THIRD_PASSWORD = "Third-Secret-88";

    private final List<String> secrets = new ArrayList<>();
    private final List<GraphQlResponse> plainResponses = new ArrayList<>();
    private ListAppender<ILoggingEvent> appender;
    private Logger root;
    private Level previousLevel;

    @BeforeEach
    void captureLogs() {
        root = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        previousLevel = root.getLevel();
        root.setLevel(Level.DEBUG);
        appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
    }

    @AfterEach
    void releaseLogs() {
        root.detachAppender(appender);
        root.setLevel(previousLevel);
    }

    private GraphQlResponse plain(GraphQlResponse response) {
        plainResponses.add(response);
        return response;
    }

    private Session authPayload(GraphQlResponse response, String operation) {
        assertThat(response.value("$.errors")).as(response.body()).isNull();
        Session session = sessionOf(response, operation);
        secrets.add(session.accessToken());
        secrets.add(session.refreshToken());
        return session;
    }

    @Test
    void noSecretReachesTheLogsOrAnyOtherResponse_TECH4() {
        String email = "leak@example.com";
        secrets.add(PASSWORD);
        secrets.add(SECOND_PASSWORD);
        secrets.add(THIRD_PASSWORD);

        plain(register("leak.test", email, PASSWORD));
        String verifyCode = latestCode(email);
        secrets.add(verifyCode);
        plain(verifyEmail(email, "000000".equals(verifyCode) ? "111111" : "000000"));
        Session verified = authPayload(verifyEmail(email, verifyCode), "verifyEmail");
        plain(login("leak.test", "Wrong1Password"));
        Session signedIn = authPayload(login("leak.test", PASSWORD), "login");
        Session refreshed = authPayload(refresh(signedIn.refreshToken()), "refreshSession");
        plain(refresh(signedIn.refreshToken()));
        plain(me(refreshed.accessToken()));
        clock.advance(Duration.ofSeconds(61));
        plain(requestReset(email));
        String resetCode = latestCode(email);
        secrets.add(resetCode);
        Session afterReset = authPayload(resetPassword(email, resetCode, SECOND_PASSWORD), "resetPassword");
        plain(changePassword("Wrong1Password", THIRD_PASSWORD, afterReset.accessToken()));
        plain(changePassword(SECOND_PASSWORD, THIRD_PASSWORD, afterReset.accessToken()));
        plain(logout(afterReset.refreshToken(), afterReset.accessToken()));
        Session last = authPayload(login(email, THIRD_PASSWORD), "login");
        plain(deleteAccount("Wrong1Password", last.accessToken()));
        plain(deleteAccount(THIRD_PASSWORD, last.accessToken()));
        assertThat(verified.userId()).isNotNull();

        // Inputs rejected by validation must not be echoed back or logged either.
        String weakNew = "Zq9xKm7";
        String noDigit = "OnlyLettersSecretXyz";
        String tooLong = "Aa1" + "Q".repeat(130);
        secrets.addAll(List.of(weakNew, noDigit, tooLong));
        register("leak.test2", "leak2@example.com", PASSWORD);
        String code2 = latestCode("leak2@example.com");
        secrets.add(code2);
        Session again = authPayload(verifyEmail("leak2@example.com", code2), "verifyEmail");
        plain(changePassword(PASSWORD, weakNew, again.accessToken()));
        plain(changePassword(PASSWORD, noDigit, again.accessToken()));
        plain(changePassword(PASSWORD, tooLong, again.accessToken()));
        plain(register("leak.test3", "leak3@example.com", noDigit));
        plain(register("leak.test3", "leak3@example.com", tooLong));
        plain(resetPassword("leak2@example.com", "123456", weakNew));
        plain(resetPassword("leak2@example.com", "123456", tooLong));
        plain(login("leak.test2", tooLong));
        plain(deleteAccount(tooLong, again.accessToken()));

        assertThat(secrets).allSatisfy(secret -> assertThat(secret).isNotBlank());
        for (GraphQlResponse response : plainResponses) {
            for (String secret : secrets) {
                assertThat(response.body()).as("response body must not contain a secret").doesNotContain(secret);
            }
        }
        List<String> lines = new ArrayList<>();
        for (ILoggingEvent event : appender.list) {
            String line = event.getFormattedMessage();
            if (event.getThrowableProxy() != null) {
                line += "\n" + ThrowableProxyUtil.asString(event.getThrowableProxy());
            }
            lines.add(line);
        }
        assertThat(lines).isNotEmpty();
        for (String line : lines) {
            for (String secret : secrets) {
                assertThat(line).as("log line must not contain a secret").doesNotContain(secret);
            }
        }
        // The account really is gone, so the whole flow ran to its end.
        assertThat(count("SELECT count(*) FROM user_account WHERE username = 'leak.test'")).isZero();
    }
}
