package com.gezgin.common.error;

/** The place does not exist: {@code PLACE_NOT_FOUND} (API_CONTRACT section 5). */
public class PlaceNotFoundException extends GezginException {

    public PlaceNotFoundException() {
        super(ErrorCode.PLACE_NOT_FOUND, "No such place");
    }
}
