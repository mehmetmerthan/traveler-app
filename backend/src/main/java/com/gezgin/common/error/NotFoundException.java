package com.gezgin.common.error;

/**
 * The target does not exist, or is hidden from the viewer by privacy or blocking. Both cases must
 * look identical to the client (API_CONTRACT section 7).
 */
public class NotFoundException extends GezginException {

    public NotFoundException(String message) {
        super(ErrorCode.NOT_FOUND, message);
    }
}
