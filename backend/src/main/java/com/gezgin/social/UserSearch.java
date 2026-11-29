package com.gezgin.social;

import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.graphql.RankCursor;
import com.gezgin.common.ratelimit.RateLimiter;
import com.gezgin.common.text.TextFolding;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import com.gezgin.social.SocialViews.UserConnectionView;
import com.gezgin.social.SocialViews.UserEdgeView;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * User search (BR-19.1, PRD section 10). The text and the stored first name, last name, username and full name go through
 * the same folding ({@code TextFolding} in Java, {@code gezgin_fold} in SQL), so case, accents and the four Turkish forms of
 * the letter i never matter. A user matches when one of the four values starts with the text (rank 0) or contains it (rank
 * 1); results are ordered by rank, then username (code-point order, case-insensitive), then id, which is total and stable.
 * The viewer is left out; blocked (either direction) and suspended users are left out by the policy's own SQL predicate while
 * the page is cut, so a page is never short because of them. Every user is then built by the profile module through the policy
 * (a private account appears with its basic identity and {@code isContentHidden}, BR-12.7).
 */
@Service
class UserSearch {

    static final int MIN_TEXT_LENGTH = 2;
    static final int MAX_TEXT_LENGTH = 100;
    private static final Duration LIMIT_WINDOW = Duration.ofMinutes(1);

    private final JdbcClient jdbc;
    private final ProfileDirectory profiles;
    private final RateLimiter limiter;
    private final SocialProperties properties;

    UserSearch(JdbcClient jdbc, ProfileDirectory profiles, RateLimiter limiter, SocialProperties properties) {
        this.jdbc = jdbc;
        this.profiles = profiles;
        this.limiter = limiter;
        this.properties = properties;
    }

    /** One hit: the user, its rank and the username key that orders it. */
    private record Hit(UUID id, long rank, String key) {}

    @Transactional(readOnly = true)
    UserConnectionView search(UUID viewerId, String text, Integer first, String after) {
        String trimmed = text == null ? "" : text.strip();
        int length = trimmed.codePointCount(0, trimmed.length());
        String folded = TextFolding.fold(trimmed);
        if (length < MIN_TEXT_LENGTH || length > MAX_TEXT_LENGTH || folded.isEmpty()) {
            throw new ValidationFailedException("text", "Size");
        }
        int size = SocialService.pageSize(first);
        RankCursor cursor = RankCursor.decode(after);
        UUID cursorId = cursor == null ? null : cursor.tieAsId();
        limiter.hit("users-search:" + viewerId, properties.searchesPerUserPerMinute(), LIMIT_WINDOW);

        String escaped = TextFolding.escapeLike(folded);
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM (
                    SELECT a.id,
                           CASE WHEN %1$s THEN 0 ELSE 1 END AS rank_value,
                           lower(a.username) COLLATE "C" AS username_key
                    FROM user_account a JOIN user_profile p ON p.user_id = a.id
                    WHERE a.id <> :viewer AND %2$s AND %3$s
                ) t
                """.formatted(anyLike(":prefix", "gezgin_fold(p.first_name)", "gezgin_fold(p.last_name)",
                        "gezgin_fold(a.username)", "gezgin_fold(p.first_name || ' ' || p.last_name)"),
                VisibilityPolicy.foundSql("a.id"),
                anyLike(":contains", "gezgin_fold(p.first_name)", "gezgin_fold(p.last_name)", "gezgin_fold(a.username)",
                        "gezgin_fold(p.first_name || ' ' || p.last_name)")));
        if (cursor != null) {
            sql.append("WHERE (t.rank_value, t.username_key, t.id) > (:rank, :key, :id)\n");
        }
        sql.append("ORDER BY t.rank_value, t.username_key, t.id LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString())
                .param("viewer", viewerId)
                .param("prefix", escaped + "%")
                .param("contains", "%" + escaped + "%")
                .param("limit", size + 1);
        if (cursor != null) {
            spec = spec.param("rank", cursor.rank()).param("key", cursor.key()).param("id", cursorId);
        }
        List<Hit> rows = spec.query((rs, n) -> new Hit(rs.getObject("id", UUID.class), rs.getInt("rank_value"),
                rs.getString("username_key"))).list();

        boolean hasNext = rows.size() > size;
        List<Hit> page = hasNext ? rows.subList(0, size) : rows;
        Map<UUID, UserView> users = profiles.users(viewerId, page.stream().map(Hit::id).toList());
        List<UserEdgeView> edges = new ArrayList<>();
        for (Hit hit : page) {
            UserView user = users.get(hit.id());
            if (user != null) {
                edges.add(new UserEdgeView(new RankCursor(hit.rank(), hit.key(), hit.id().toString()).encode(), user));
            }
        }
        String end = page.isEmpty() ? null
                : new RankCursor(page.get(page.size() - 1).rank(), page.get(page.size() - 1).key(),
                        page.get(page.size() - 1).id().toString()).encode();
        return new UserConnectionView(edges, new PageInfoView(hasNext && end != null, end));
    }

    private static String anyLike(String parameter, String... columns) {
        List<String> parts = new ArrayList<>();
        for (String column : columns) {
            parts.add(column + " LIKE " + parameter);
        }
        return "(" + String.join(" OR ", parts) + ")";
    }
}
