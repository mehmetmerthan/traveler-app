package com.gezgin.common.error;

import java.util.Map;

/** The device is outside the effective radius of the place: {@code TOO_FAR_FROM_PLACE} with both distances (BR-3.6). */
public class TooFarFromPlaceException extends GezginException {

    public TooFarFromPlaceException(int distanceMeters, int allowedMeters) {
        super(ErrorCode.TOO_FAR_FROM_PLACE, "Too far from the place",
                Map.of("distanceMeters", distanceMeters, "allowedMeters", allowedMeters));
    }
}
