package com.gezgin.checkin;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The public interface of the visit map for other modules (statistics, P5-06). The city of a place is defined once, by
 * {@link VisitMapRepository} (BR-1.3); this class only exposes answers built on that definition, so no module keeps a
 * second copy of the city key. It applies no privacy rule: the caller decides whether the user's content may be shown.
 */
@Component
public class VisitMapDirectory {

    /** The city a user visited most: {@code key} as in {@code VisitedCity.key}, {@code visitCount} the user's check-ins in it. */
    public record MostVisitedCity(String key, String name, String provinceCode, String countryCode, int visitCount) {}

    private final VisitMapRepository repository;

    VisitMapDirectory(VisitMapRepository repository) {
        this.repository = repository;
    }

    /**
     * The city with the most non-deleted check-ins of the user; ties go to the more recent last visit in the city, then to the
     * lower key (byte order of the key text). A place without a city is in no city, so it never counts here.
     */
    @Transactional(readOnly = true)
    public Optional<MostVisitedCity> mostVisitedCity(UUID userId) {
        return repository.mostVisitedCity(userId);
    }
}
