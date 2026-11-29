package com.gezgin.checkin;

import com.gezgin.checkin.CheckInRepository.CheckInRow;
import com.gezgin.checkin.CheckInViews.CheckInConnectionView;
import com.gezgin.checkin.CheckInViews.CheckInEdgeView;
import com.gezgin.checkin.CheckInViews.CheckInRulesView;
import com.gezgin.checkin.CheckInViews.CheckInView;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.PlaceNotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.graphql.PageInfoView;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.place.PlaceDirectory;
import com.gezgin.social.Visibility;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The reads of the check-in contract: by id, by user (the journal and the visits at one place) and by place. Every row goes
 * through {@link CheckInAccess} before a view is built (BR-12.8, BR-13.2, BR-13.3), so a hidden check-in is
 * indistinguishable from a missing one. Deleted check-ins are never selected (BR-6.2).
 */
@Service
class CheckInQueries {

    static final int DEFAULT_PAGE_SIZE = 20;
    static final int MAX_PAGE_SIZE = 50;

    /** Technical bounds of the place list (not rule values): rows read per query and rows examined per request. */
    static final int DEFAULT_MIN_BATCH = 50;
    static final int DEFAULT_MAX_SCANNED_ROWS = 1000;

    private volatile int minBatch = DEFAULT_MIN_BATCH;
    private volatile int maxScannedRows = DEFAULT_MAX_SCANNED_ROWS;

    /** Lets a test shrink the technical bounds of the place list; tests restore the defaults afterwards. */
    void setScanBounds(int minBatchRows, int maxScannedRowsPerRequest) {
        this.minBatch = minBatchRows;
        this.maxScannedRows = maxScannedRowsPerRequest;
    }

    private final CheckInRepository repository;
    private final CheckInAccess access;
    private final CheckInViewAssembler assembler;
    private final PlaceDirectory places;
    private final RuntimeSettings settings;

    CheckInQueries(CheckInRepository repository, CheckInAccess access, CheckInViewAssembler assembler,
            PlaceDirectory places, RuntimeSettings settings) {
        this.repository = repository;
        this.access = access;
        this.assembler = assembler;
        this.places = places;
        this.settings = settings;
    }

    /** The rule values of the compose screen (BR-2). */
    CheckInRulesView rules() {
        return new CheckInRulesView(settings.get(Settings.CHECKIN_MAX_PHOTOS),
                settings.get(Settings.CHECKIN_CAPTION_MAX_LENGTH), settings.get(Settings.MEDIA_MAX_UPLOAD_BYTES));
    }

    /** One check-in; unknown, deleted and hidden ones are NOT_FOUND. */
    @Transactional(readOnly = true)
    CheckInView checkIn(UUID viewerId, String id) {
        UUID checkInId = CheckInValidation.requireUuid(id, "id");
        return repository.find(checkInId)
                .filter(row -> !row.deleted() && (row.userId().equals(viewerId) || access.mayView(viewerId, row.userId())))
                .flatMap(row -> assembler.assembleOne(viewerId, row))
                .orElseThrow(() -> new NotFoundException("No such check-in"));
    }

    /**
     * The check-ins of one user, optionally at one place. An unknown, blocked or suspended user is NOT_FOUND; a user whose
     * content is hidden from the viewer gives an empty connection (API_CONTRACT section 7).
     */
    @Transactional(readOnly = true)
    CheckInConnectionView userCheckIns(UUID viewerId, String userId, String placeId, Integer first, String after) {
        UUID target = CheckInValidation.requireUuid(userId, "userId");
        UUID place = placeId == null ? null : CheckInValidation.requireUuid(placeId, "placeId");
        int size = pageSize(first);
        CheckInCursor cursor = CheckInCursor.decode(after);
        Visibility decision = access.decision(viewerId, target).orElseThrow(() -> new NotFoundException("No such user"));
        if (place != null && places.find(place).isEmpty()) {
            throw new PlaceNotFoundException();
        }
        if (decision.contentHidden()) {
            return empty();
        }
        List<CheckInRow> rows = repository.page(target, place, cursor, size + 1);
        boolean hasNext = rows.size() > size;
        return connection(viewerId, hasNext ? rows.subList(0, size) : rows, hasNext, null);
    }

    /**
     * The check-ins at a place that the viewer may see (BR-13.3): hidden authors are left out silently. Because the
     * policy decides per author, rows are read in batches and filtered until the page is full; at most
     * {@value #DEFAULT_MAX_SCANNED_ROWS} rows are examined per request, after which the page is returned as it is with
     * {@code hasNextPage} true and a cursor that continues after the last examined row.
     */
    @Transactional(readOnly = true)
    CheckInConnectionView placeCheckIns(UUID viewerId, String placeId, Integer first, String after) {
        UUID place = CheckInValidation.requireUuid(placeId, "placeId");
        int size = pageSize(first);
        CheckInCursor cursor = CheckInCursor.decode(after);
        if (places.find(place).isEmpty()) {
            throw new PlaceNotFoundException();
        }
        Map<UUID, Boolean> mayView = new HashMap<>();
        List<CheckInRow> visible = new ArrayList<>();
        int batchSize = Math.max(size + 1, minBatch);
        int scanned = 0;
        CheckInCursor position = cursor;
        boolean exhausted = false;
        boolean capped = false;
        scan:
        while (true) {
            List<CheckInRow> batch = repository.page(null, place, position, batchSize);
            for (CheckInRow row : batch) {
                scanned++;
                position = CheckInCursor.of(row.createdAt(), row.id());
                if (mayView.computeIfAbsent(row.userId(), author -> row.userId().equals(viewerId)
                        || access.mayView(viewerId, author))) {
                    visible.add(row);
                    if (visible.size() > size) {
                        break scan;
                    }
                }
            }
            if (batch.size() < batchSize) {
                exhausted = true;
                break;
            }
            if (scanned >= maxScannedRows) {
                capped = true;
                break;
            }
        }
        if (visible.size() > size) {
            return connection(viewerId, visible.subList(0, size), true, null);
        }
        return connection(viewerId, visible, capped && !exhausted, capped ? position.encode() : null);
    }

    private CheckInConnectionView connection(UUID viewerId, List<CheckInRow> rows, boolean hasNext, String endCursor) {
        Map<UUID, CheckInView> views = assembler.assemble(viewerId, rows).stream()
                .collect(Collectors.toMap(CheckInView::id, Function.identity()));
        List<CheckInEdgeView> edges = new ArrayList<>();
        for (CheckInRow row : rows) {
            CheckInView view = views.get(row.id());
            if (view != null) {
                edges.add(new CheckInEdgeView(CheckInCursor.of(row.createdAt(), row.id()).encode(), view));
            }
        }
        String last = edges.isEmpty() ? endCursor : edges.get(edges.size() - 1).cursor();
        return new CheckInConnectionView(edges, new PageInfoView(hasNext && last != null, endCursor != null ? endCursor : last));
    }

    private static CheckInConnectionView empty() {
        return new CheckInConnectionView(List.of(), new PageInfoView(false, null));
    }

    private static int pageSize(Integer first) {
        int size = first == null ? DEFAULT_PAGE_SIZE : first;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationFailedException("first", "Range");
        }
        return size;
    }
}
