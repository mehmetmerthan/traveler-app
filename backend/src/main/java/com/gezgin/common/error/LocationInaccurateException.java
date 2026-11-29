package com.gezgin.common.error;

import java.util.Map;

/** The device reports no accuracy or one worse than the limit: {@code LOCATION_INACCURATE} with {@code maxAccuracyMeters} (BR-3.5). */
public class LocationInaccurateException extends GezginException {

    public LocationInaccurateException(int maxAccuracyMeters) {
        super(ErrorCode.LOCATION_INACCURATE, "The device position is not accurate enough",
                Map.of("maxAccuracyMeters", maxAccuracyMeters));
    }
}
