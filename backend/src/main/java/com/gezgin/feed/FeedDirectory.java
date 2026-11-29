package com.gezgin.feed;

import com.gezgin.feed.FeedRepository.CommentOwnerRow;
import com.gezgin.feed.FeedViews.CommentView;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The public interface of the feed module for the notification module: comments by id, as the viewer sees them. A comment
 * that is deleted, or whose author does not exist for the viewer (blocked either way, suspended), is absent from the answer,
 * exactly like an unknown id. The caller has already established that the viewer may see the check-in.
 */
@Component
public class FeedDirectory {

    private final FeedRepository repository;
    private final ProfileDirectory profiles;

    FeedDirectory(FeedRepository repository, ProfileDirectory profiles) {
        this.repository = repository;
        this.profiles = profiles;
    }

    /** The live comments among {@code commentIds}, keyed by id, in a fixed number of statements. */
    @Transactional(readOnly = true)
    public Map<UUID, CommentView> comments(UUID viewerId, Collection<UUID> commentIds) {
        if (commentIds.isEmpty()) {
            return Map.of();
        }
        List<CommentOwnerRow> rows = repository.liveCommentsWithOwner(commentIds);
        Map<UUID, UserView> authors = profiles.users(viewerId, rows.stream().map(r -> r.comment().authorId()).distinct().toList());
        Map<UUID, CommentView> result = new HashMap<>();
        for (CommentOwnerRow row : rows) {
            UserView author = authors.get(row.comment().authorId());
            if (author != null) {
                boolean canDelete = row.comment().authorId().equals(viewerId) || row.ownerId().equals(viewerId);
                result.put(row.comment().id(), new CommentView(row.comment().id(), row.comment().checkInId(), author,
                        row.comment().body(), row.comment().createdAt(), canDelete));
            }
        }
        return result;
    }
}
