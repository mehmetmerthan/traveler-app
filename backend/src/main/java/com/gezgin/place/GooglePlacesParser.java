package com.gezgin.place;

import com.gezgin.place.PlaceProvider.ProviderPlace;
import com.gezgin.place.PlaceProviderException.Kind;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the JSON of the Google Places API (New): the {@code places} array of Nearby Search and Text Search, a single
 * Place of Place Details, and the standard Google error body {@code {"error": {"code", "message", "status"}}}.
 * Pure functions, so the shapes are unit-tested without network access.
 *
 * <p>Region fields (BR-18.5) come from {@code addressComponents}: {@code country} (short text, ISO 3166-1 alpha-2),
 * {@code administrative_area_level_1} (province or state) and the locality, which in Turkey is the district
 * ({@code administrative_area_level_2}) and elsewhere the {@code locality}, then {@code sublocality}, then level 2.
 */
final class GooglePlacesParser {

    /** The field mask of searches (the {@code places.} prefix is required for list responses). */
    static final String SEARCH_FIELD_MASK = "places.id,places.displayName,places.formattedAddress,places.location,"
            + "places.types,places.primaryType,places.addressComponents";

    /** The field mask of Place Details (no prefix). */
    static final String DETAILS_FIELD_MASK =
            "id,displayName,formattedAddress,location,types,primaryType,addressComponents";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private GooglePlacesParser() {}

    /** Parses a search response; an empty object (no matches) gives an empty list. Places that cannot be used are skipped. */
    static List<ProviderPlace> parsePlaces(String body) {
        JsonNode root = read(body);
        List<ProviderPlace> result = new ArrayList<>();
        for (JsonNode node : root.path("places")) {
            parsePlace(node).ifPresent(result::add);
        }
        return result;
    }

    /** Parses one Place (Place Details); empty when the place lacks an id, a name or a position. */
    static Optional<ProviderPlace> parsePlace(JsonNode node) {
        String id = text(node.path("id"));
        String name = text(node.path("displayName").path("text"));
        JsonNode location = node.path("location");
        if (id == null || name == null || !location.path("latitude").isNumber() || !location.path("longitude").isNumber()) {
            return Optional.empty();
        }
        double latitude = location.path("latitude").asDouble();
        double longitude = location.path("longitude").asDouble();
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            return Optional.empty();
        }
        List<String> types = new ArrayList<>();
        for (JsonNode type : node.path("types")) {
            types.add(type.asString());
        }
        String country = null;
        String level1 = null;
        String level2 = null;
        String locality = null;
        String sublocality = null;
        for (JsonNode component : node.path("addressComponents")) {
            List<String> componentTypes = new ArrayList<>();
            for (JsonNode type : component.path("types")) {
                componentTypes.add(type.asString());
            }
            if (componentTypes.contains("country")) {
                country = text(component.path("shortText"));
            } else if (componentTypes.contains("administrative_area_level_1")) {
                level1 = text(component.path("longText"));
            } else if (componentTypes.contains("administrative_area_level_2")) {
                level2 = text(component.path("longText"));
            } else if (componentTypes.contains("locality")) {
                locality = text(component.path("longText"));
            } else if (componentTypes.contains("sublocality") || componentTypes.contains("sublocality_level_1")) {
                sublocality = text(component.path("longText"));
            }
        }
        if (country == null || country.length() != 2) {
            return Optional.empty();
        }
        boolean turkey = "TR".equalsIgnoreCase(country);
        String town = turkey ? first(level2, locality, sublocality) : first(locality, sublocality, level2);
        return Optional.of(new ProviderPlace("GOOGLE", id, null, name,
                GoogleTypeMapping.categoryOf(text(node.path("primaryType")), types), latitude, longitude,
                text(node.path("formattedAddress")), town, level1, null, country.toUpperCase(java.util.Locale.ROOT)));
    }

    /** The error of a non-2xx response as a safe message (status and Google status name, no request data). */
    static PlaceProviderException errorOf(int httpStatus, String body) {
        String status = null;
        try {
            status = text(read(body).path("error").path("status"));
        } catch (PlaceProviderException e) {
            // A body that is not JSON (an HTML error page of a proxy) still maps by HTTP status.
        }
        Kind kind;
        if (httpStatus == 429 || "RESOURCE_EXHAUSTED".equals(status)) {
            kind = Kind.QUOTA_EXCEEDED;
        } else if (httpStatus >= 500 || "UNAVAILABLE".equals(status) || "DEADLINE_EXCEEDED".equals(status)) {
            kind = Kind.UNAVAILABLE;
        } else {
            kind = Kind.REJECTED;
        }
        return new PlaceProviderException(kind, "Google Places answered HTTP " + httpStatus
                + (status == null ? "" : " " + status));
    }

    private static JsonNode read(String body) {
        if (body == null || body.isBlank()) {
            return JSON.createObjectNode();
        }
        try {
            return JSON.readTree(body);
        } catch (RuntimeException e) {
            throw new PlaceProviderException(Kind.BAD_RESPONSE, "Google Places returned a body that is not JSON");
        }
    }

    static JsonNode readTree(String body) {
        return read(body);
    }

    private static String text(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asString();
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static String first(String... values) {
        for (String value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }
}
