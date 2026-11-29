package com.gezgin.place;

/** GraphQL inputs of the places contract (API_CONTRACT section 10, "Places and check-ins"). Validation arrives with P3-02. */
public final class PlaceInputs {

    private PlaceInputs() {}

    /** {@code PositionInput}: a position in WGS 84 degrees. */
    public record PositionInput(double latitude, double longitude) {}
}
