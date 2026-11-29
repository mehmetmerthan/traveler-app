package com.gezgin.gamification;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.gamification.MonthlyCloseRepository.ArchiveRow;
import com.gezgin.gamification.MonthlyCloseRepository.ClosedMonthRow;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The archive of finalized months for the admin API (PRD MCH-6, API_CONTRACT {@code adminMonthlyLeaderboard}, added by P6-01; the
 * archive is not a user-facing feature). It returns the frozen ranking exactly as the close wrote it: dense ranks over every
 * ranked user (no viewer, no block filtering), the points and the tie-break time at the freeze. The user is the live account when it
 * still exists; after an account deletion the row stays with {@code userId} null and no identity (BR-16.11, DATA_MODEL section 9).
 * The caller (the admin module) is responsible for the admin check.
 */
@Service
public class LeaderboardArchive {

    /** The default and the largest page of {@link #ranking}. */
    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int MAX_PAGE_SIZE = 200;
    private static final Pattern MONTH = Pattern.compile("^[0-9]{4}-(0[1-9]|1[0-2])$");

    /** A finalized month. */
    public record ClosedMonth(String month, Instant finalizedAt, int rankedUsers) {}

    /**
     * One frozen row. {@code userId}, {@code username}, {@code firstName} and {@code lastName} are null when the account was deleted.
     */
    public record ArchivedEntry(int rank, UUID userId, String username, String firstName, String lastName, int points,
            Instant lastChangedAt) {}

    /** A page of a closed month's frozen ranking; {@code afterRank} of the next page is the last rank of this one. */
    public record ArchivePage(ClosedMonth month, List<ArchivedEntry> entries, boolean hasNext) {}

    private final MonthlyCloseRepository repository;
    private final JdbcClient jdbc;

    LeaderboardArchive(MonthlyCloseRepository repository, JdbcClient jdbc) {
        this.repository = repository;
        this.jdbc = jdbc;
    }

    /** Every finalized month, newest first. */
    @Transactional(readOnly = true)
    public List<ClosedMonth> closedMonths() {
        return repository.closedMonths().stream().map(LeaderboardArchive::view).toList();
    }

    /**
     * The frozen ranking of a closed month, {@code first} rows after rank {@code afterRank} (0 for the start).
     *
     * @param first 1 to {@link #MAX_PAGE_SIZE}; null means {@link #DEFAULT_PAGE_SIZE}
     * @return empty when the month is not closed (an open month has no frozen ranking)
     * @throws ValidationFailedException for a malformed month, a page size out of range or a negative rank
     */
    @Transactional(readOnly = true)
    public Optional<ArchivePage> ranking(String month, Integer first, int afterRank) {
        if (month == null || !MONTH.matcher(month).matches()) {
            throw new ValidationFailedException("month", "Format");
        }
        int size = first == null ? DEFAULT_PAGE_SIZE : first;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationFailedException("first", "Range");
        }
        if (afterRank < 0) {
            throw new ValidationFailedException("after", "Range");
        }
        Optional<ClosedMonthRow> closed = repository.closedMonth(month);
        if (closed.isEmpty()) {
            return Optional.empty();
        }
        List<ArchiveRow> rows = repository.entries(month, afterRank, size + 1);
        boolean hasNext = rows.size() > size;
        List<ArchiveRow> page = hasNext ? rows.subList(0, size) : rows;
        List<UUID> ids = page.stream().map(ArchiveRow::userId).filter(java.util.Objects::nonNull).toList();
        java.util.Map<UUID, String[]> names = new java.util.HashMap<>();
        if (!ids.isEmpty()) {
            jdbc.sql("""
                    SELECT a.id, a.username, p.first_name, p.last_name FROM user_account a
                      JOIN user_profile p ON p.user_id = a.id WHERE a.id IN (:ids)""").param("ids", ids)
                    .query((rs, n) -> {
                        names.put(rs.getObject("id", UUID.class), new String[] {rs.getString("username"),
                                rs.getString("first_name"), rs.getString("last_name")});
                        return 0;
                    }).list();
        }
        List<ArchivedEntry> entries = page.stream().map(row -> {
            String[] name = row.userId() == null ? null : names.get(row.userId());
            return new ArchivedEntry(row.rank(), name == null ? null : row.userId(), name == null ? null : name[0],
                    name == null ? null : name[1], name == null ? null : name[2], row.points(), row.lastChangedAt());
        }).toList();
        return Optional.of(new ArchivePage(view(closed.get()), entries, hasNext));
    }

    private static ClosedMonth view(ClosedMonthRow row) {
        return new ClosedMonth(row.month(), row.finalizedAt(), row.entries());
    }
}
