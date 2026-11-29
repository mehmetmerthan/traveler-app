package com.gezgin.common.error;

/** The check-in carries no device position: {@code LOCATION_REQUIRED} (BR-3.5). */
public class LocationRequiredException extends GezginException {

    public LocationRequiredException() {
        super(ErrorCode.LOCATION_REQUIRED, "A device position is required");
    }
}
