package com.gezgin.checkin;

import java.util.List;

/** GraphQL inputs of the check-in contract (API_CONTRACT section 10, "Places and check-ins"). Validation is in {@code CheckInValidation} and {@code CheckInService}. */
public final class CheckInInputs {

    private CheckInInputs() {}

    /** {@code CheckInPositionInput}: the device position; used for validation and audit only (BR-3.11). */
    public record CheckInPositionInput(double latitude, double longitude, Double accuracyMeters, boolean isMocked) {}

    /** {@code CreateCheckInInput}. */
    public record CreateCheckInInput(
            String clientRequestId,
            String placeId,
            CheckInPositionInput position,
            String caption,
            List<String> mediaIds) {}

    /** {@code UpdateCheckInInput}: a null caption or media list is unchanged. */
    public record UpdateCheckInInput(String checkInId, String caption, List<String> mediaIds) {}

    /** {@code DeleteCheckInInput}. */
    public record DeleteCheckInInput(String checkInId) {}
}
