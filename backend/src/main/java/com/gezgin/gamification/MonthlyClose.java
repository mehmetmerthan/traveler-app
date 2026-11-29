package com.gezgin.gamification;

import com.gezgin.gamification.MonthlyCloseRepository.ArchiveRow;
import com.gezgin.notification.NotificationDirectory;
import com.gezgin.notification.NotificationDirectory.NewNotification;
import com.gezgin.notification.NotificationType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The monthly close (BR-11, PRD section 22): freezes the global monthly ranking of a finished month into the archive, grants the
 * winner badges, notifies the winners and marks the month finalized, all in <b>one transaction per month</b> (BR-11.2). A month
 * is finalized at most once (BR-11.3, the {@code monthly_close} primary key): a second run, a run on every instance and two
 * racing runs do nothing more (BR-22.5). Nothing is reset (BR-11.5): the next month simply has its own rows.
 *
 * <p><b>The procedure</b> (the D-076 contract of DATA_MODEL section 10; every step is in the transaction of the month):
 * <ol>
 *   <li>the close-run lock (one close at a time), and a look at the marker: closed means done;
 *   <li>the account and statistics rows of the probable winners (the top three as far as is known), in ascending id order: the
 *       winner grants need them, and a statistics row is never requested while a month lock is held (statistics rows come before
 *       monthly rows in the lock order);
 *   <li>the month gate, exclusively: waits for the awards of that month in flight and keeps new ones out (a late award is recorded
 *       without touching the month, {@code PointLedger}); then the marker row of {@code monthly_close};
 *   <li>{@code FOR SHARE} on every monthly row with points, ascending by user id: a reversal or an award of such a row waits for
 *       this transaction and, after it, sees the marker and leaves the month alone (BR-6.4); a reversal that ran first has
 *       already reduced the value that is read next;
 *   <li>only now the ranking is read and frozen into {@code monthly_leaderboard_entry} (one statement: dense ranks 1..n, BR-10.4
 *       order, suspended and unverified users not ranked, BR-10.7);
 *   <li>ranks 1 to 3 get their winner badge ({@link BadgeEngine#grantMonthlyWinner}, no points, no {@code BADGE_EARNED}) and the
 *       {@code MONTHLY_CHAMPION} notification (BR-11.6: only the ranks that exist). If a winner was not among the users locked in
 *       step 2 (a rare change between the first read and the locks) the transaction is rolled back and repeated with the new
 *       candidates instead of waiting for a statistics row while holding the month: it cannot deadlock.
 * </ol>
 *
 * <p><b>Notifications and push.</b> The notification rows are created in the close transaction through
 * {@link NotificationDirectory#createSafely} (a failure of one never fails or rolls back the close, D-071) and the push is sent
 * only after the commit by the notification module's dispatcher (BR-11.4); a close that rolls back leaves neither.
 *
 * <p><b>When.</b> A month is due when it has ended in the app time zone and the grace period has passed
 * ({@code gezgin.leaderboard.close-grace}, default five minutes: a check-in stamped before midnight has long committed). The run
 * at startup and then every {@code gezgin.leaderboard.close-interval} ({@link MonthlyCloseJob}) closes every due month that is not
 * closed yet, oldest first (catch-up after a downtime, BR-11.1).
 */
@Service
public class MonthlyClose {

    private static final Logger LOG = LoggerFactory.getLogger(MonthlyClose.class);
    private static final Pattern MONTH = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
    /** Ranks 1, 2 and 3 get a badge (BR-11.2). */
    static final int WINNERS = 3;
    private static final int MAX_ATTEMPTS = 5;

    /** The first attempt's candidates were not the winners: the transaction is repeated (see the procedure, step 6). */
    private static final class WinnersChanged extends RuntimeException {
        WinnersChanged() {
            super("the winners changed while the close was locking", null, false, false);
        }
    }

    private final MonthlyCloseRepository repository;
    private final BadgeEngine badges;
    private final NotificationDirectory notifications;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final ZoneId appZone;
    private final Duration grace;

    MonthlyClose(MonthlyCloseRepository repository, BadgeEngine badges, NotificationDirectory notifications,
            PlatformTransactionManager transactionManager, Clock clock, ZoneId appZoneId,
            @Value("${gezgin.leaderboard.close-grace:PT5M}") Duration grace) {
        this.repository = repository;
        this.badges = badges;
        this.notifications = notifications;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.appZone = appZoneId;
        this.grace = grace;
    }

    /**
     * Closes every due month that is not closed yet, oldest first, and stops at the first failure (a later month must not be
     * finalized before an earlier one). Safe to call at any time, on any number of instances.
     *
     * @return the months this call closed, oldest first
     */
    public List<String> closeDueMonths() {
        Instant now = clock.instant();
        Optional<String> earliest = repository.earliestMonth();
        List<String> closed = new ArrayList<>();
        if (earliest.isEmpty()) {
            return closed;
        }
        YearMonth lastDue = YearMonth.from(now.minus(grace).atZone(appZone)).minusMonths(1);
        for (YearMonth month = YearMonth.parse(earliest.get()); !month.isAfter(lastDue); month = month.plusMonths(1)) {
            if (!repository.isClosed(month.toString()) && closeMonth(month.toString())) {
                closed.add(month.toString());
            }
        }
        return closed;
    }

    /**
     * Closes one month that is due (it has ended and the grace period has passed).
     *
     * @return true when this call closed it, false when it was already closed (a repeat or a racing run: nothing changed)
     * @throws IllegalArgumentException for a malformed month or one that is not due: a month still open is never frozen
     */
    public boolean closeMonth(String month) {
        if (month == null || !MONTH.matcher(month).matches()) {
            throw new IllegalArgumentException("A month is YYYY-MM");
        }
        Instant dueAt = YearMonth.parse(month).plusMonths(1).atDay(1).atStartOfDay(appZone).toInstant().plus(grace);
        if (clock.instant().isBefore(dueAt)) {
            throw new IllegalArgumentException("The month " + month + " is not over yet");
        }
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                Boolean closed = transaction.execute(status -> closeInTransaction(month));
                return Boolean.TRUE.equals(closed);
            } catch (WinnersChanged e) {
                LOG.info("Monthly close of {} repeats: the winners changed while it was locking (attempt {})", month, attempt);
            }
        }
        throw new IllegalStateException("The monthly close of " + month + " did not settle");
    }

    private boolean closeInTransaction(String month) {
        repository.lockCloseRuns();
        if (repository.isClosed(month)) {
            return false;
        }
        Set<UUID> locked = new HashSet<>(repository.lockAccountsAndStats(repository.topRanked(month, WINNERS)));
        repository.lockMonthGateExclusive(month);
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        if (!repository.insertMarker(month, now)) {
            return false;
        }
        long rows = repository.lockMonthRows(month);
        int ranked = repository.freeze(month);
        List<ArchiveRow> winners = repository.topEntries(month, WINNERS);
        for (ArchiveRow winner : winners) {
            if (!locked.contains(winner.userId())) {
                throw new WinnersChanged();
            }
        }
        for (ArchiveRow winner : winners) {
            badges.grantMonthlyWinner(winner.userId(), winner.rank(), month, now).ifPresent(earnedId -> notifications
                    .createSafely(new NewNotification(winner.userId(), NotificationType.MONTHLY_CHAMPION, null, null, null,
                            repository.badgeOfEarned(earnedId).orElse(null), null, month)));
        }
        LOG.info("Closed month {}: {} ranked user(s) from {} row(s), {} winner(s)", month, ranked, rows, winners.size());
        return true;
    }
}
